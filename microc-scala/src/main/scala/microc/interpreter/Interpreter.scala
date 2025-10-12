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
  case VarPointer(variable: Binding)

/** Mutable bindings */
class Binding(
  val name: String,
  val prev: Option[Binding],
  var value: Option[Value] = None
):
  def find(what: String): Option[Binding] =
    if name == what then Some(this) else prev.flatMap(_.find(what))

/** LexicalScope shorthand */
type LexicalScope = Option[Binding]
extension (scope: LexicalScope)
  def find(name: String): Option[Binding] =
    scope.flatMap(_.find(name))

/** Stateful interpreter of the program */
class Interpreter(program: ast.Program, stdin: Reader, stdout: Writer):
  private var lexicalScope: LexicalScope = None
  private val mainFunctionName: String = "main"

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
    program.funs.find(_.name == mainFunctionName) match
      case None => throw ExecutionException.errorMissingMainFunction(program)

      case Some(main) =>
        // Bring all functions into scope
        for fun <- program.funs do declare(fun)

        val mainCallLoc = CodeLoc(0, 0)
        // Call the main function
        val ret = evaluate(
          ast.CallFuncExpr(
            ast.Identifier(mainFunctionName, mainCallLoc),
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
      case ast.Null(loc)                            => Value.Null
      case ast.Number(value, loc)                   => Value.Number(value)
      case ast.Identifier(name, loc)                =>
        lexicalScope.find(name) match {
          case Some(value) => value.
          case None => throw ExecutionException.errorUninitializedReference(loc)
        }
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

  /** Declares and adds a new binding to [[lexicalScope]] */
  def declare(declaration: ast.Decl): Unit =
    declaration match
      case ast.IdentifierDecl(name, loc) =>
        lexicalScope = Some(Binding(name, lexicalScope))
      case fun @ ast.FunDecl(name, params, block, loc) =>
        lexicalScope = Some(Binding(name, lexicalScope, Some(Function(fun))))

case class ExecutionException(message: String, loc: Loc)
    extends ProgramException(message):
  override def format(reporter: Reporter): String =
    reporter.formatError("execution", message, loc)

object ExecutionException:
  def errorUndefined(name: String, loc: Loc): ExecutionException =
    ExecutionException(s"Variable $name used before definition")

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
