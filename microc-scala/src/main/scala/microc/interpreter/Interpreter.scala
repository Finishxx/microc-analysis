package microc.interpreter

import microc.ast.*
import microc.cli.Reporter
import microc.interpreter.Value.*
import microc.{ProgramException, ast}

import java.io.{Reader, Writer}

/**
 * Values in microc programs - immutable
 */
enum Value:
  case Number(value: Int)
  case Function(decl: ast.FunDecl)
  case Null
  case HeapPointer(value: Value)
  case VarPointer(variable: Variable)

class Variable(val name: String, var value: Option[Value] = None)

/** Stateful interpreter of the program */
class Interpreter(program: ast.Program, stdin: Reader, stdout: Writer):

  private type GlobalScope = Map[String, Function]
  private object GlobalScope:
    def fromFunctions(functions: List[FunDecl]): GlobalScope =
      functions.map[(String, Function)](f => f.name -> Function(f)).toMap

  private type LocalScope = Map[String, Variable]

  private var localScopes: List[LocalScope] = List.empty
  private var globalScope: GlobalScope = Map.empty
  private val mainName: String = "main"

  private enum ScopeSearch:
    case Local(variable: Variable)
    case Global(fun: Function)
    case NotFound

    /** Get value from whenever it comes from */
    def getValue: Option[Value] =
      this match
        case Local(variable) => variable.value
        case Global(fun)     => Some(fun)
        case NotFound        => None

  /** First looks in the top local scope then in global scope */
  private def searchScope(name: String): ScopeSearch =
    localScopes.head.get(name) match
      case Some(value) => ScopeSearch.Local(value)

      case None =>
        globalScope.get(name) match
          case Some(fun) => ScopeSearch.Global(fun)
          case None      => ScopeSearch.NotFound

  /**
   * Interprets a program
   *
   * @param mainArgs
   *   the arguments to the main function
   * @return
   *   the result of the main function
   */
  def run(mainArgs: List[Int]): Int =
    // Put function declarations into lexicalScope
    program.funs.find(_.name == mainName) match
      case None => throw ExecutionException.errorMissingMainFunction(program)

      case Some(main) =>
        // Bring all functions into scope
        globalScope = GlobalScope.fromFunctions(program.funs)

        val mainCallLoc = CodeLoc(0, 0)
        // Call the main function
        val ret = evaluate(
          ast.CallFuncExpr(
            ast.Identifier(mainName, mainCallLoc),
            mainArgs.map(ast.Number(_, mainCallLoc)),
            mainCallLoc
          )
        )

        // Pass along the main function return value
        ret match
          case Value.Number(ret) => ret
          case _ => throw ExecutionException.errorNonIntReturn(main)

  /** Evaluate ane expression for its value */
  def evaluate(expression: ast.Expr): Value =
    expression match
      case ast.Null(loc)          => Value.Null
      case ast.Number(value, loc) => Value.Number(value)
      case ast.Identifier(name, loc) =>
        searchScope(name).getValue.getOrElse(
          throw ExecutionException.errorUninitializedReference(loc)
        )

      case ast.BinaryOp(operator, left, right, loc) => ???
      case ast.CallFuncExpr(targetFun, args, loc)   => ???
      case ast.Input(loc)                           => ???
      case ast.Alloc(expr, loc)                     => ???
      case ast.VarRef(id, loc)                      => ???
      case ast.Deref(pointer, loc)                  => ???
      case ast.Record(fields, loc)                  => ???
      case ast.FieldAccess(record, field, loc)      => ???

  /** Execute a statement for its side effect */
  def execute(statement: Stmt): Unit =
    statement match
      case block: ast.StmtInNestedBlock => ???
      case block: ast.Block             => ???
      case ast.ReturnStmt(expr, loc)    => ???
      case ast.VarStmt(decls, loc)      => ???

case class ExecutionException(message: String, loc: Loc)
    extends ProgramException(message):
  override def format(reporter: Reporter): String =
    reporter.formatError("execution", message, loc)

object ExecutionException:
  def errorUndefined(name: String, loc: Loc): ExecutionException =
    ExecutionException(s"Variable $name used before definition", loc)

  def errorMissingMainFunction(program: Program): ExecutionException =
    ExecutionException(
      s"Missing main function, declared functions are ${program.funs.map(_.name)}",
      program.loc
    )

  def errorIO(loc: Loc, cause: Throwable): ExecutionException =
    ExecutionException(s"I/O error ${cause.getMessage}", loc)

  def errorNonRecordFieldAccess(loc: Loc, value: Value): ExecutionException =
    ExecutionException(s"Non-record ($value) field access", loc)

  def errorNonExistingFieldAccess(loc: Loc, field: String): ExecutionException =
    ExecutionException(s"Non-existing field ($field) access", loc)

  def errorNullDereference(loc: Loc): ExecutionException =
    ExecutionException(s"Null-pointer pointer dereference", loc)

  def errorNonPointerDereference(loc: Loc, value: Value): ExecutionException =
    ExecutionException(s"Non-pointer ($value) pointer dereference", loc)

  def errorNonIntCondition(loc: Loc, value: Value): ExecutionException =
    ExecutionException(s"Non-integer ($value) condition guard", loc)

  def errorNonIntReturn(fun: FunDecl): ExecutionException =
    ExecutionException(
      s"Non-integer return from function ${fun.name}",
      fun.block.ret.expr.loc
    )

  def errorNonIntOutput(loc: Loc, value: Value): ExecutionException =
    ExecutionException(s"Non-integer ($value) output", loc)

  def errorNonIntInput(loc: Loc, value: String): ExecutionException =
    ExecutionException(s"Non-integer ($value) input", loc)

  def errorNonIntArithmetics(loc: Loc): ExecutionException =
    ExecutionException(s"Non-integer arithmetic operation", loc)

  def errorUninitializedReference(loc: Loc): ExecutionException =
    ExecutionException(s"Uninitialized variable", loc)

  def errorNonFunctionApplication(loc: Loc, value: Value): ExecutionException =
    ExecutionException(s"Non-function ($value) application", loc)

  def errorRecordNestedFields(loc: Loc): ExecutionException =
    ExecutionException("Nested records are not supported, use pointers", loc)

  def errorNotAssignableExpression(expr: Expr): ExecutionException =
    ExecutionException(s"Expression is not assignable ($expr)", expr.loc)

  def errorInvalidArgumentList(
    loc: Loc,
    fun: FunDecl,
    actual: Int
  ): ExecutionException =
    ExecutionException(
      s"Invalid argument list: expected ${fun.params.size}, got: $actual",
      loc
    )

  def errorDivByZero(loc: Loc): ExecutionException =
    ExecutionException(s"Division by zero", loc)
