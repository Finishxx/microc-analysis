package microc.interpreter

import microc.ProgramException
import microc.ast.*
import microc.cli.Reporter

import scala.collection.mutable
import java.io.Reader
import java.io.Writer

/**
 * Values in microc programs
 */
sealed trait Val

class Interpreter(program: Program, stdin: Reader, stdout: Writer):

  /**
   * Interprets a program
   *
   * @param mainArgs
   *   the arguments to the main function
   * @return
   *   the result of the main function
   */
  def run(mainArgs: List[Int]): Int =
    // TODO: 3. implement
    ???

case class ExecutionException(message: String, loc: Loc)
    extends ProgramException(message):
  override def format(reporter: Reporter): String =
    reporter.formatError("execution", message, loc)

object ExecutionException:
  def errorMissingMainFunction(program: Program): ExecutionException =
    ExecutionException(
      s"Missing main function, declared functions are ${program.funs.map(_.name)}",
      program.loc
    )

  def errorIO(loc: Loc, cause: Throwable): ExecutionException =
    ExecutionException(s"I/O error ${cause.getMessage}", loc)

  def errorNonRecordFieldAccess(loc: Loc, value: Val): ExecutionException =
    ExecutionException(s"Non-record ($value) field access", loc)

  def errorNonExistingFieldAccess(loc: Loc, field: String): ExecutionException =
    ExecutionException(s"Non-existing field ($field) access", loc)

  def errorNullDereference(loc: Loc): ExecutionException =
    ExecutionException(s"Null-pointer pointer dereference", loc)

  def errorNonPointerDereference(loc: Loc, value: Val): ExecutionException =
    ExecutionException(s"Non-pointer ($value) pointer dereference", loc)

  def errorNonIntCondition(loc: Loc, value: Val): ExecutionException =
    ExecutionException(s"Non-integer ($value) condition guard", loc)

  def errorNonIntReturn(fun: FunDecl): ExecutionException =
    ExecutionException(
      s"Non-integer return from function ${fun.name}",
      fun.block.ret.expr.loc
    )

  def errorNonIntOutput(loc: Loc, value: Val): ExecutionException =
    ExecutionException(s"Non-integer ($value) output", loc)

  def errorNonIntInput(loc: Loc, value: String): ExecutionException =
    ExecutionException(s"Non-integer ($value) input", loc)

  def errorNonIntArithmetics(loc: Loc): ExecutionException =
    ExecutionException(s"Non-integer arithmetic operation", loc)

  def errorUninitializedReference(loc: Loc): ExecutionException =
    ExecutionException(s"Uninitialized variable", loc)

  def errorNonFunctionApplication(loc: Loc, value: Val): ExecutionException =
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
