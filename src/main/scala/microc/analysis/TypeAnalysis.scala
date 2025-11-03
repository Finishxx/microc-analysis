package microc.analysis

import microc.analysis.Type.*
import microc.ast
import microc.ast.*

/** The result of the type analysis */
type Types = Map[ast.Decl, Type]

def typeAnalysis(program: Program, declarations: Declarations): Types = ???

// 0. Do SemanticAnalysis to get Identifier->Decl
// 1. Add singular terms - int
// 2. Go through the AST and do the unification

/** Generates the constraints for the particular node -> doesn't walk tree! */
def constraints(
  node: ast.AstNode,
  declarations: Declarations
): List[TypeConstraint] =
  node match
    case expr: Expr =>
      expr match
        case ast.Null(loc) =>
          // null: ⟦null⟧ = ↑ α^2 ... where a^2 is a fresh type variable
          List(TypeConstraint(ExpressionVariable(expr), Type.Fresh))
        case ast.Number(value, loc) => Nil
        case Identifier(name, loc)  => Nil
        case BinaryOp(operator, left, right, loc) =>
          operator match
            case ast.BinaryOperator.== =>
              // E_1 == E_2: ⟦E_1⟧ = ⟦E_2⟧ ∧ ⟦E_1 == E_2⟧ = int
              List(
                TypeConstraint(ExpressionVariable(expr), Type.Int),
                TypeConstraint(
                  ExpressionVariable(left),
                  ExpressionVariable(right)
                )
              )
            case ast.BinaryOperator.+ | ast.BinaryOperator.- |
                ast.BinaryOperator.* | ast.BinaryOperator./ |
                ast.BinaryOperator.> =>
              // E1 op E_2: ⟦E_1⟧ = ⟦E_2⟧ = ⟦E_1 op E_2⟧ = int
              List(
                TypeConstraint(ExpressionVariable(expr), Type.Int),
                TypeConstraint(ExpressionVariable(left), Type.Int),
                TypeConstraint(ExpressionVariable(right), Type.Int)
              )
        case CallFuncExpr(targetFun, args, loc) =>
          // E(E_1, ..., E_n): ⟦E⟧ = (⟦E_1⟧, ..., ⟦E_n⟧) -> ⟦E(E_1, ..., E_n)⟧
          List(
            TypeConstraint(
              ExpressionVariable(targetFun),
              FunctionType(
                args.map(ExpressionVariable.apply),
                ExpressionVariable(expr)
              )
            )
          )
        case Input(loc) =>
          // input: ⟦input⟧ = int
          List(TypeConstraint(ExpressionVariable(expr), Type.Int))
        case Alloc(what, loc) =>
          // alloc E: ⟦alloc E⟧ = ↑⟦E⟧
          List(
            TypeConstraint(
              ExpressionVariable(expr),
              PointerType(ExpressionVariable(what))
            )
          )
        case VarRef(id, loc) =>
          // &X: ⟦&X⟧ = ↑⟦X⟧
          List(
            TypeConstraint(
              ExpressionVariable(expr),
              PointerType(DeclarationVariable(declarations(id)))
            )
          )
        case Deref(pointer, loc) =>
          // *E: ⟦E⟧ = ↑⟦*E⟧
          List(
            TypeConstraint(
              ExpressionVariable(pointer),
              PointerType(ExpressionVariable(expr))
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
                      DeclarationVariable(declarations(id)),
                      ExpressionVariable(right)
                    )
                  )
                case IndirectWrite(Deref(pointer, loc)) =>
                  // *E_1 = E_2: ⟦E_1⟧ = ↑⟦E_2⟧
                  List(
                    TypeConstraint(
                      ExpressionVariable(pointer),
                      PointerType(ExpressionVariable(right))
                    )
                  )
                // TODO: Come back to records later
                case DirectFieldWrite(record, field, loc)  => ???
                case IndirectFieldWrite(deref, field, loc) => ???
            case NestedBlockStmt(body, loc)                 => Nil
            case IfStmt(guard, thenBranch, elseBranch, loc) =>
              // if (E) {S}: ⟦E⟧ = int
              List(TypeConstraint(ExpressionVariable(guard), Type.Int))
            case WhileStmt(guard, block, loc) =>
              // while (E) {S}: ⟦E⟧ = int
              List(TypeConstraint(ExpressionVariable(guard), Type.Int))
            case OutputStmt(what, loc) =>
              // output E: ⟦E⟧ = int
              List(TypeConstraint(ExpressionVariable(what), Type.Int))
        case block: Block          => Nil
        case ReturnStmt(expr, loc) => Nil
        case VarStmt(decls, loc)   => Nil
    case decl: Decl =>
      decl match
        case IdentifierDecl(name, loc) => Nil
        case FunDecl(name, params, block, loc) =>
          // X(X1,…,Xn){ … return E;}: ⟦X⟧ = (⟦X1⟧,…,⟦Xn⟧) → ⟦E⟧
          List(
            TypeConstraint(
              DeclarationVariable(decl),
              FunctionType(
                params.map(DeclarationVariable.apply),
                ExpressionVariable(block.ret.expr)
              )
            )
          )
    case RecordField(name, expr, loc) => ??? // TODO: Later when we decide to do recors
    case Program(funs, loc)           => Nil

/** ⟦left⟧ == ⟦right⟧ */
case class TypeConstraint(left: Type, right: Type)

enum Type:

  var parent: Type = this

  case Fresh

  /** Concrete type */
  case Int

  /** Pointer to */
  case PointerType(to: Type)

  /** Function type */
  case FunctionType(args: List[Type], ret: Type)

  /** Type variable of a non-identifier expression */
  case ExpressionVariable(expr: ast.Expr)

  /** Function name, parameter, local variable */
  case DeclarationVariable(identifier: ast.Decl)

// TODO: Finish implementation
enum UnificationError:
  case ConstructorError
  case ArityError
