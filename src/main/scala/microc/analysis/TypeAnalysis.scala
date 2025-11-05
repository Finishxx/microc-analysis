package microc.analysis

import cats.Order
import cats.collections.DisjointSets
import cats.data.{EitherT, State}
import cats.syntax.all.*
import microc.analysis.Type.*
import microc.{ProgramException, ast}
import microc.ast.*
import microc.ast.given
import ast.BinaryOperator.*
import cats.collections.DisjointSets.*
import microc.analysis.UnificationError.{ArityError, ConstructorError}

import scala.annotation.tailrec

/** The result of the type analysis */
type Types = Map[DeclarationType, Type]

type AnalysisState[A] = State[DisjointSets[Type], A]

/** We fast-fail using [[UnificationError]], else accumulate DisjointSets */
type Unification = EitherT[AnalysisState, UnificationError, Unit]

/** ⟦left⟧ == ⟦right⟧ */
case class TypeConstraint(left: Type, right: Type)

object DeclarationConstraint {}

enum Type:
  /** Fresh type variable - differentiated by loc where they are from */
  case TypeVariable(from: Loc)

  /** Concrete type */
  case Int

  /** Pointer to */
  case PointerType(to: Type)

  /** Function type */
  case FunctionType(args: List[Type], ret: Type)

  /** Type variable of a non-identifier expression */
  case ExpressionType(expr: ast.Expr)

  /** Function name, parameter, local variable */
  case DeclarationType(declaration: ast.Decl)

  def prettyPrint: String =
    this match
      case Type.TypeVariable(from) => s"α$from"
      case Type.Int                => "int"
      case Type.PointerType(to)    => s"↑${to.prettyPrint}"
      case Type.FunctionType(args, ret) =>
        s"(${args.map(_.prettyPrint).mkString(",")}) -> ${ret.prettyPrint}"
      case Type.ExpressionType(expr) => s"⟦$expr⟧"
      case Type.DeclarationType(declaration) =>
        declaration match
          case IdentifierDecl(name, loc) => s"⟦$name$loc⟧"
          case FunDecl(name, params, block, loc) =>
            s"$name(${params.map(_.name).mkString(",")}{...}:$loc"

enum UnificationError:
  case ConstructorError(left: Type, right: Type)
  case ArityError(left: Type, right: Type, leftArity: Int, rightArity: Int)

/** Generates constraints and does unification in the State */
def unifyNode(node: AstNode, declarations: Declarations): Unification =
  val typeConstraints = constraints(node, declarations)
  typeConstraints.traverseVoid(unifyConstraint)

/** Unifies new type constraints in the State */
def unifyConstraint(
  constraint: TypeConstraint
): Unification =
  for
    left: Type <- EitherT.right(find(constraint.left).map(_.get))
    right: Type <- EitherT.right(find(constraint.right).map(_.get))

    _ <-
      if left == right then EitherT.right(State.pure(()))
      else
        (left, right) match

          // Look for type variables
          // Always unify variable under concrete type
          case (_: TypeVariable, _) | (_: ExpressionType, _) |
              (_: DeclarationType, _) =>
            EitherT.right(union(left, right).void)
          case (_, _: TypeVariable) | (_, _: ExpressionType) |
              (_, _: DeclarationType) =>
            EitherT.right(union(right, left).void)

          // Both types are concrete!
          case (Type.Int, Type.Int) =>
            EitherT.right(union(left, right).void)

          case (PointerType(l), PointerType(r)) =>
            for
              _ <- EitherT.right(union(left, right).void)
              _ <- unifyConstraint(TypeConstraint(l, r))
            yield ()

          case (FunctionType(lArgs, lRet), FunctionType(rArgs, rRet)) =>
            if lArgs.size != rArgs.size then
              EitherT.leftT[AnalysisState, Unit](
                ArityError(left, right, lArgs.size, rArgs.size)
              )
            else
              EitherT.right(union(left, right).void)
              for
                _ <- EitherT.right(union(left, right).void)
                _ <- (lArgs zip rArgs).traverseVoid { case (a1, a2) =>
                  unifyConstraint(TypeConstraint(a1, a2))
                }
                _ <- unifyConstraint(TypeConstraint(lRet, rRet))
              yield ()

          case _ =>
            EitherT.leftT[AnalysisState, Unit](ConstructorError(left, right))
  yield ()

def typeAnalysis(program: Program, declarations: Declarations): Types =
  val computation = traverseAstWithState(program, unifyNode(_, declarations))
  val initialState = DisjointSets(Type.Int)

  val (finalSets, result) = computation.value.run(initialState).value

  // Reading the solution after all constraints have been processed is then easy.
  // For each program variable or expression that has an associated type variable,
  // simply invoke Find to find the canonical representative of its equivalence class.
  // If the canonical representative has sub-terms (for example, in the term τ we say
  // that τ is a sub-term), find the solution recursively for each sub-term. The only
  // complication arises if this recursion through the sub-terms leads to an infinite
  // type, in which case we introduce a μ term accordingly.
  result match
    case Left(error) => ???
    case Right(_)    => getTypes(finalSets) // TODO: Maybe have Either here

/**
 * A generic, pre-order AST traversal function that applies a stateful action
 * [[f]] at each node.
 */
def traverseAstWithState(
  node: AstNode,
  f: AstNode => Unification
): Unification =
  for
    _ <- f(node) // Traverse this node
    _ <- node.children.toList // Traverse children
      .traverse(child => traverseAstWithState(child, f))
      .void
  yield ()

/** Given union-ed disjoint sets computes the types */
def getTypes(sets: DisjointSets[Type]): Types =
  val disjoints = sets.toSets._2
  val declarationTypes: Iterable[DeclarationType] =
    disjoints.toScalaMap.values.flatMap(_.toList).collect {
      case t: DeclarationType => t
    }
  Map.from(declarationTypes.map(t => t -> sets.find(t)._2.get))

// 0. Do SemanticAnalysis to get Identifier->Decl
// 1. Add singular terms - int
// 2. Go through the AST and do the unification

/** Generates the constraints for the particular node -> doesn't walk tree! */
def constraints(
  node: AstNode,
  declarations: Declarations
): List[TypeConstraint] =
  node match
    case expr: Expr =>
      expr match
        case ast.Null(loc) =>
          // null: ⟦null⟧ = ↑α^2 ... where a^2 is a fresh type variable
          List(
            TypeConstraint(ExpressionType(expr), PointerType(TypeVariable(loc)))
          )
        case ast.Number(value, loc) =>
          // I: [[I]] = int
          List(TypeConstraint(ExpressionType(expr), Type.Int))
        case Identifier(name, loc) => Nil
        case BinaryOp(operator, left, right, loc) =>
          operator match
            case BinaryOperator.== =>
              // E_1 == E_2: ⟦E_1⟧ = ⟦E_2⟧ ∧ ⟦E_1 == E_2⟧ = int
              List(
                TypeConstraint(ExpressionType(expr), Type.Int),
                TypeConstraint(ExpressionType(left), ExpressionType(right))
              )
            case + | - | * | / | > =>
              // E1 op E_2: ⟦E_1⟧ = ⟦E_2⟧ = ⟦E_1 op E_2⟧ = int
              List(
                TypeConstraint(ExpressionType(expr), Type.Int),
                TypeConstraint(ExpressionType(left), Type.Int),
                TypeConstraint(ExpressionType(right), Type.Int)
              )
        case CallFuncExpr(targetFun, args, loc) =>
          // E(E_1, ..., E_n): ⟦E⟧ = (⟦E_1⟧, ..., ⟦E_n⟧) -> ⟦E(E_1, ..., E_n)⟧
          List(
            TypeConstraint(
              ExpressionType(targetFun),
              FunctionType(args.map(ExpressionType.apply), ExpressionType(expr))
            )
          )
        case Input(loc) =>
          // input: ⟦input⟧ = int
          List(TypeConstraint(ExpressionType(expr), Type.Int))
        case Alloc(what, loc) =>
          // alloc E: ⟦alloc E⟧ = ↑⟦E⟧
          List(
            TypeConstraint(
              ExpressionType(expr),
              PointerType(ExpressionType(what))
            )
          )
        case VarRef(id, loc) =>
          // &X: ⟦&X⟧ = ↑⟦X⟧
          List(
            TypeConstraint(
              ExpressionType(expr),
              PointerType(DeclarationType(declarations(id)))
            )
          )
        case Deref(pointer, loc) =>
          // *E: ⟦E⟧ = ↑⟦*E⟧
          List(
            TypeConstraint(
              ExpressionType(pointer),
              PointerType(ExpressionType(expr))
            )
          )
        // TODO: Get back to records later..
        case ast.Record(fields, loc)         => ???
        case FieldAccess(record, field, loc) => ???
    case stmt: Stmt =>
      stmt match
        case block: StmtInNestedBlock =>
          block match
            case AssignStmt(left, right, loc) =>
              left match
                case DirectWrite(id) =>
                  // X = E: ⟦X⟧ = ⟦E⟧
                  List(
                    TypeConstraint(
                      DeclarationType(declarations(id)),
                      ExpressionType(right)
                    )
                  )
                case IndirectWrite(Deref(pointer, loc)) =>
                  // *E_1 = E_2: ⟦E_1⟧ = ↑⟦E_2⟧
                  List(
                    TypeConstraint(
                      ExpressionType(pointer),
                      PointerType(ExpressionType(right))
                    )
                  )
                // TODO: Come back to records later
                case DirectFieldWrite(record, field, loc)  => ???
                case IndirectFieldWrite(deref, field, loc) => ???
                case _ => throw Exception("Lol wot XDD")
            case NestedBlockStmt(body, loc)                 => Nil
            case IfStmt(guard, thenBranch, elseBranch, loc) =>
              // if (E) {S}: ⟦E⟧ = int
              List(TypeConstraint(ExpressionType(guard), Type.Int))
            case WhileStmt(guard, block, loc) =>
              // while (E) {S}: ⟦E⟧ = int
              List(TypeConstraint(ExpressionType(guard), Type.Int))
            case OutputStmt(what, loc) =>
              // output E: ⟦E⟧ = int
              List(TypeConstraint(ExpressionType(what), Type.Int))
        case block: Block          => Nil
        case ReturnStmt(expr, loc) => Nil
        case VarStmt(decls, loc)   => Nil
    case decl: Decl =>
      decl match
        case IdentifierDecl(name, loc)         => Nil
        case FunDecl(name, params, block, loc) =>
          // X(X1,…,Xn){ … return E;}: ⟦X⟧ = (⟦X1⟧,…,⟦Xn⟧) → ⟦E⟧
          val paramTypes = params.map(DeclarationType.apply)
          val retType = ExpressionType(block.ret.expr)
          val genericConstraint =
            TypeConstraint(
              DeclarationType(decl),
              FunctionType(
                paramTypes,
                retType
              )
            )
          if name != "main" then List(genericConstraint)
          else
            // main(X1,…,Xn) {… return E;}: ⟦X1⟧ = … = ⟦Xn⟧ = ⟦E⟧ = int
            val equals = paramTypes :+ retType :+ Type.Int
            val pairs = for
              (x, idxX) <- equals.zipWithIndex
              (y, idxY) <- equals.zipWithIndex
              if idxX < idxY
            yield (x, y)
            genericConstraint :: pairs.map(TypeConstraint.apply)
    case RecordField(name, expr, loc) =>
      ??? // TODO: Later when we decide to do records
    case Program(funs, loc) => Nil

// Just cats things generated by Gemini
given Order[Type] = new Order[Type]:
  // 1. Assign a stable integer tag to each constructor
  private def tag(t: Type): Int = t match
    case Type.Int                => 0
    case Type.PointerType(_)     => 1
    case Type.FunctionType(_, _) => 2
    case Type.TypeVariable(_)    => 3
    case Type.ExpressionType(_)  => 4
    case Type.DeclarationType(_) => 5

  @tailrec
  def compare(x: Type, y: Type): Int =
    // 2. Compare the tags first
    val tagCompare = tag(x).compare(tag(y))
    if tagCompare != 0 then return tagCompare

    // 3. If tags are the same, they must be the same constructor.
    //    Now compare their contents.
    (x, y) match
      case (Type.Int, Type.Int) => 0 // Nothing to compare

      case (Type.PointerType(to1), Type.PointerType(to2)) =>
        compare(to1, to2) // Recursive call

      case (Type.FunctionType(args1, ret1), Type.FunctionType(args2, ret2)) =>
        // Order[List[Type]] uses this same given Order[Type]
        val argCmp = Order[List[Type]].compare(args1, args2)
        if argCmp != 0 then argCmp else compare(ret1, ret2)

      case (Type.TypeVariable(l1), Type.TypeVariable(l2)) =>
        Order[Loc].compare(l1, l2)

      case (Type.ExpressionType(e1), Type.ExpressionType(e2)) =>
        Order[ast.Expr].compare(e1, e2)

      case (Type.DeclarationType(d1), Type.DeclarationType(d2)) =>
        Order[ast.Decl].compare(d1, d2)

      case _ =>
        // This case should be impossible due to the tag check,
        // but we include it for exhaustivity.
        0
