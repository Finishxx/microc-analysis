package microc.analysis

import microc.ast
import microc.ast.{
  Alloc,
  AssignStmt,
  BinaryOp,
  Block,
  CallFuncExpr,
  Decl,
  Deref,
  Expr,
  FieldAccess,
  FunDecl,
  Identifier,
  IdentifierDecl,
  IfStmt,
  Input,
  NestedBlockStmt,
  OutputStmt,
  Program,
  RecordField,
  ReturnStmt,
  Stmt,
  StmtInNestedBlock,
  VarRef,
  VarStmt,
  WhileStmt
}

/** The result of the type analysis */
type Types = Map[ast.Decl, Type]

def typeAnalysis(program: Program, declarations: Declarations): Types = ???

// 0. Do SemanticAnalysis to get Identifier->Decl
// 1. Add singular terms - int
// 2. Go through the AST and do the unification

def constraints(
  node: ast.AstNode,
  declarations: Declarations
): List[TypeConstraint] =
  node match
    case expr: Expr =>
      expr match
        case ast.Null(loc)                        => ???
        case ast.Number(value, loc)               => ???
        case Identifier(name, loc)                => ???
        case BinaryOp(operator, left, right, loc) => ???
        case CallFuncExpr(targetFun, args, loc)   => ???
        case Input(loc)                           => ???
        case Alloc(expr, loc)                     => ???
        case VarRef(id, loc)                      => ???
        case Deref(pointer, loc)                  => ???
        case ast.Record(fields, loc)              => ???
        case FieldAccess(record, field, loc)      => ???
    case stmt: Stmt =>
      stmt match
        case block: StmtInNestedBlock =>
          block match
            case AssignStmt(left, right, loc)               => ???
            case NestedBlockStmt(body, loc)                 => ???
            case IfStmt(guard, thenBranch, elseBranch, loc) => ???
            case WhileStmt(guard, block, loc)               => ???
            case OutputStmt(expr, loc)                      => ???
        case block: Block          => ???
        case ReturnStmt(expr, loc) => ???
        case VarStmt(decls, loc)   => ???
    case decl: Decl =>
      decl match
        case IdentifierDecl(name, loc)         => ???
        case FunDecl(name, params, block, loc) => ???
    case RecordField(name, expr, loc) => ???
    case Program(funs, loc)           => ???

/** [[left]] == [[right]] */
case class TypeConstraint(left: Type, right: Type)

enum Type:

  var parent: Type = this

  /** Concrete type */
  case Int

  /** Pointer to */
  case Pointer(to: Type)

  /** Function type */
  case Function(args: List[Type], ret: Type)

  /** Type variable of a non-identifier expression */
  case ExpressionVariable(expr: ast.Expr)

  /** Function name, parameter, local variable */
  case IdentifierVariable(identifier: ast.Identifier)

// TODO: Finish implementation
enum UnificationError:
  case ConstructorError
  case ArityError
