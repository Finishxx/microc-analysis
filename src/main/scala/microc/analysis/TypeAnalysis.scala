package microc.analysis

import cats.data.{EitherT, State}
import cats.syntax.all.*
import microc.analysis.Type.*
import microc.analysis.UnificationError.{ArityError, ConstructorError}
import microc.analysis.UnionFind.*
import microc.ast
import microc.ast.BinaryOperator.*
import microc.ast.{*, given}

/** The result of the type analysis */
type Types = Map[DeclarationType, Type]

type AnalysisState[A] = State[UnionFind[Type], A]

/** We fast-fail using [[UnificationError]], else accumulate UnionFind */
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

  /** Recursive type */
  case RecursiveType(recursive: Type)

  def prettyPrint: String =
    this match
      case TypeVariable(from) => s"α$from"
      case Int                => "int"
      case PointerType(to)    => s"↑${to.prettyPrint}"
      case FunctionType(args, ret) =>
        s"(${args.map(_.prettyPrint).mkString(",")}) -> ${ret.prettyPrint}"
      case ExpressionType(expr) => s"⟦$expr⟧"
      case DeclarationType(declaration) =>
        declaration match
          case IdentifierDecl(name, loc) => s"⟦$name$loc⟧"
          case FunDecl(name, params, block, loc) =>
            s"⟦$name(${params.map(_.name).mkString(",")}){...}:$loc⟧"
      case RecursiveType(recursive) => s"Rec(${recursive.prettyPrint})"

def expressionType(expr: ast.Expr, declarations: Declarations): Type =
  expr match
    case id @ Identifier(_, _) => DeclarationType(declarations(id))
    case _                     => ExpressionType(expr)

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
    left: Type <- EitherT.right(insertFind(constraint.left).map(_.get))
    right: Type <- EitherT.right(insertFind(constraint.right).map(_.get))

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

def typeAnalysis(
  program: Program,
  declarations: Declarations
): Either[UnificationError, Types] =
  val computation = traverseAstWithState(program, unifyNode(_, declarations))
  val initialState = UnionFind(Type.Int)

  val (finalSets, result) = computation.value.run(initialState).value

  result match
    case Left(e)  => Left(e)
    case Right(_) => Right(getTypes(finalSets))

def typeAnalysis2(
  program: Program,
  declarations: Declarations
): UnionFind[Type] =
  val computation = traverseAstWithState(program, unifyNode(_, declarations))
  val initialState = UnionFind(Type.Int)

  val (finalSets, result) = computation.value.run(initialState).value
  finalSets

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
def getTypes(sets: UnionFind[Type]): Types =
  // Reading the solution after all constraints have been processed is then easy.
  // For each program variable or expression that has an associated type variable,
  // simply invoke Find to find the canonical representative of its equivalence class.
  // If the canonical representative has sub-terms (for example, in the term τ we say
  // that τ is a sub-term), find the solution recursively for each sub-term. The only
  // complication arises if this recursion through the sub-terms leads to an infinite
  // type, in which case we introduce a μ term accordingly.
  val disjoints = sets.toSets._2
  val declarationTypes: Iterable[DeclarationType] =
    disjoints.values.flatMap(_.toList).collect { case t: DeclarationType =>
      t
    }
  val types = Map.from(declarationTypes.map(t => t -> sets.find(t)._2.get))

  types.view.mapValues(reifyType(_, Nil, sets)).toMap

/** Make the type concrete */
def reifyType(
  current: Type,
  previous: List[Type],
  union: UnionFind[Type]
): Type =
  previous.find(_ == current) match
    case None =>
      val nextPrevious = current :: previous
      current match
        case Int => current
        case TypeVariable(from) =>
          reifyType(union.find(current)._2.get, nextPrevious, union)
        case ExpressionType(expr) =>
          reifyType(union.find(current)._2.get, nextPrevious, union)
        case PointerType(to) =>
          PointerType(reifyType(to, nextPrevious, union))
        case FunctionType(args, ret) =>
          FunctionType(
            args.map(reifyType(_, nextPrevious, union)),
            reifyType(ret, nextPrevious, union)
          )
        case DeclarationType(declaration) =>
          reifyType(union.find(current)._2.get, nextPrevious, union)
        case microc.analysis.Type.RecursiveType(_) => ???
    case Some(cycle) => RecursiveType(cycle)

/**
 * Generates the constraints for the particular node -> doesn't walk the tree!
 */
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
                TypeConstraint(expressionType(expr, declarations), Type.Int),
                TypeConstraint(expressionType(left, declarations), ExpressionType(right))
              )
            case + | - | * | / | > =>
              // E1 op E_2: ⟦E_1⟧ = ⟦E_2⟧ = ⟦E_1 op E_2⟧ = int
              List(
                TypeConstraint(expressionType(expr, declarations), Type.Int),
                TypeConstraint(expressionType(left, declarations), Type.Int),
                TypeConstraint(expressionType(right, declarations), Type.Int)
              )
        case CallFuncExpr(targetFun, args, loc) =>
          // E(E_1, ..., E_n): ⟦E⟧ = (⟦E_1⟧, ..., ⟦E_n⟧) -> ⟦E(E_1, ..., E_n)⟧
          List(
            TypeConstraint(
              expressionType(targetFun, declarations),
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
        case IdentifierDecl(name, loc) =>
          List(TypeConstraint(DeclarationType(decl), DeclarationType(decl)))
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
            ) :: params.map(decl =>
              TypeConstraint(DeclarationType(decl), DeclarationType(decl))
            )
          if name != "main" then genericConstraint
          else
            // main(X1,…,Xn) {… return E;}: ⟦X1⟧ = … = ⟦Xn⟧ = ⟦E⟧ = int
            val equals = paramTypes :+ retType :+ Type.Int
            val pairs = for
              (x, idxX) <- equals.zipWithIndex
              (y, idxY) <- equals.zipWithIndex
              if idxX < idxY
            yield (x, y)
            genericConstraint ++ pairs.map(TypeConstraint.apply)
    case RecordField(name, expr, loc) =>
      ??? // TODO: Later when we decide to do records
    case Program(funs, loc) => Nil
