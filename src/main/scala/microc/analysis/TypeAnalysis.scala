package microc.analysis

import cats.collections.DisjointSets
import cats.data.State
import cats.syntax.all.*
import microc.analysis.Type.*
import microc.ast
import microc.ast.*

/** The result of the type analysis */
type Types = Map[Decl, Type]

type AnalysisState = State[DisjointSets[Type], Unit]


/** ⟦left⟧ == ⟦right⟧ */
case class TypeConstraint(left: Type, right: Type)

enum Type:

  /** Maybe remove and break referential transparency elsewhere */
  var parent: Type = this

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

enum UnificationError:
  case ConstructorError
  case ArityError

def typeAnalysis(program: Program, declarations: Declarations): Types =
  traverseAstWithState(program, node => 
    val typeConstraints = constraints(node)
    ???
  )
  ???

/**
 * A generic, pre-order AST traversal function that applies a stateful action
 * [[f]] at each node.
 */
def traverseAstWithState[S, A](
  node: AstNode,
  f: AstNode => State[S, A]
): State[S, Unit] =
  for
    _ <- f(node) // Traverse this node
    _ <- node.children.toList // Traverse children
      .traverse(child => traverseAstWithState(child, f))
      .void
  yield ()

/** Given union-ed disjoint sets computes the types */
def getTypes(sets: DisjointSets[Type]): Types = ???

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
          // null: ⟦null⟧ = ↑ α^2 ... where a^2 is a fresh type variable
          List(TypeConstraint(ExpressionType(expr), TypeVariable(loc)))
        case ast.Number(value, loc) => Nil
        case Identifier(name, loc)  => Nil
        case BinaryOp(operator, left, right, loc) =>
          operator match
            case ast.BinaryOperator.== =>
              // E_1 == E_2: ⟦E_1⟧ = ⟦E_2⟧ ∧ ⟦E_1 == E_2⟧ = int
              List(
                TypeConstraint(ExpressionType(expr), Type.Int),
                TypeConstraint(ExpressionType(left), ExpressionType(right))
              )
            case ast.BinaryOperator.+ | ast.BinaryOperator.- |
                ast.BinaryOperator.* | ast.BinaryOperator./ |
                ast.BinaryOperator.> =>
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

