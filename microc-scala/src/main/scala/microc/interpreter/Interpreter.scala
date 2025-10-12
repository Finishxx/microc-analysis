package microc.interpreter

import microc.ast.Loc
import microc.cli.Reporter
import microc.interpreter.ExecutionException.*
import microc.interpreter.Value.*
import microc.util.OpaqueValue
import microc.{ProgramException, ast}

import java.io.{Reader, Writer}

/** Used to distinguish different values on the heap */
opaque type HeapAllocationId = Int
object HeapAllocationId extends OpaqueValue[HeapAllocationId, Int]

/** Used to distinguish different values on the stack */
opaque type VariableId = Int
object VariableId extends OpaqueValue[VariableId, Int]

/**
 * Values in microc programs - immutable
 */
enum Value:
  case Number(value: Int)
  case Function(decl: ast.FunDecl)
  case Null
  case HeapPointer(allocation: HeapAllocation)
  case VarPointer(variable: Variable)
  case Record(fields: Map[VariableId, Variable])

class HeapAllocation(var value: Value, val id: HeapAllocationId)
class Variable(
  val name: String,
  val id: VariableId,
  var value: Option[Value] = None
)

/** Stateful interpreter of the program */
class Interpreter(program: ast.Program, stdin: Reader, stdout: Writer):

  private var heapAllocationCounter: HeapAllocationId = HeapAllocationId(0)
  private var variableCounter: VariableId = VariableId(0)

  /** Allocate a new variable and automatically assign a new id to it */
  def newVar(name: String, value: Option[Value] = None): Variable =
    val newId = variableCounter
    variableCounter = VariableId(variableCounter.raw + 1)
    Variable(name, newId, value)

  private type GlobalScope = Map[String, Function]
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
      case None => throw errorMissingMainFunction(program)

      case Some(main) =>
        // Bring all functions into scope
        for fun <- program.funs do declare(fun)

        val mainCallLoc = ast.CodeLoc(0, 0)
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
          case _                 => throw errorNonIntReturn(main)

  /** Evaluate ane expression for its value */
  def evaluate(expression: ast.Expr): Value =
    expression match
      case ast.Null(loc)          => Value.Null
      case ast.Number(value, loc) => Value.Number(value)
      case ast.Identifier(name, loc) =>
        searchScope(name).getValue.getOrElse(
          throw errorUninitializedReference(loc)
        )

      case ast.BinaryOp(operator, left, right, loc) =>
        val leftEval = evaluate(left)
        val rightEval = evaluate(right)

        operator match
          case ast.BinaryOperator.+ =>
            (leftEval, rightEval) match
              case (Number(l), Number(r)) => Number(l + r)
              case _                      => throw errorNonIntArithmetics(loc)

          case ast.BinaryOperator.- =>
            (leftEval, rightEval) match
              case (Number(l), Number(r)) => Number(l - r)
              case _                      => throw errorNonIntArithmetics(loc)

          case ast.BinaryOperator.* =>
            (leftEval, rightEval) match
              case (Number(l), Number(r)) => Number(l * r)
              case _                      => throw errorNonIntArithmetics(loc)

          case ast.BinaryOperator./ =>
            (leftEval, rightEval) match
              case (Number(l), Number(r)) => Number(l / r)
              case _                      => throw errorNonIntArithmetics(loc)

          case ast.BinaryOperator.> =>
            (leftEval, rightEval) match
              case (Number(l), Number(r)) => Number(if l > r then 1 else 0)
              case _                      => throw errorNonIntArithmetics(loc)

          case ast.BinaryOperator.== =>
            (leftEval, rightEval) match
              case (Number(l), Number(r)) => Number(if l == r then 1 else 0)
              case (VarPointer(l), VarPointer(r)) =>
                Number(if l.id == r.id then 1 else 0)
              case (HeapPointer(l), HeapPointer(r)) =>
                Number(if l.id == r.id then 1 else 0)
              case _ => throw errorNonIntArithmetics(loc)

      case ast.CallFuncExpr(targetFun, args, loc) =>
        val funVal = evaluate(targetFun)
        funVal match
          case Function(funDecl) =>
            if funDecl.params.size != args.size then
              throw errorInvalidArgumentList(loc, funDecl, args.size)

            // -- Prepare new stack frame
            // - Prepare parameters
            val newScope = funDecl.params
              .zip(args)
              .map((param, arg) =>
                param.name -> newVar(param.name, Some(evaluate(arg)))
              )
              .toMap

            localScopes = newScope :: localScopes

            try execute(funDecl.block)
            catch
              case ReturnException(value) =>
                // Pop stack frame
                localScopes = localScopes.tail
                return value

            throw Exception("During function call there was no value returned!")

          case _ =>
            throw errorNonFunctionApplication(loc, funVal)

      case ast.Input(loc) =>
        try
          val sb = StringBuilder()
          var c = stdin.read()
          // Skip any leading whitespace
          while c != -1 && c.toChar.isWhitespace do c = stdin.read()
          // Read number characters
          while c != -1 && !c.toChar.isWhitespace do
            sb.append(c.toChar)
            c = stdin.read()
          Number(sb.toString.toInt)
        catch case e: Throwable => throw ExecutionException.errorIO(loc, e)

      case ast.Alloc(expr, loc) =>
        val value = evaluate(expr)
        val allocId = heapAllocationCounter
        heapAllocationCounter = HeapAllocationId(heapAllocationCounter.raw + 1)
        HeapPointer(HeapAllocation(value, allocId))

      case ast.VarRef(id, loc) =>
        searchScope(id.name) match
          case ScopeSearch.Local(variable) => VarPointer(variable)
          case _: ScopeSearch.Global | ScopeSearch.NotFound =>
            throw ExecutionException.errorUndefined(id.name, loc)

      // TODO: Does not work well with deref into assignment...
      case ast.Deref(pointer, loc) =>
        evaluate(pointer) match
          case Value.HeapPointer(allocation) => allocation.value
          case Value.VarPointer(variable) =>
            variable.value match
              case Some(value) => value
              case None =>
                throw ExecutionException.errorUninitializedReference(loc)
          case v @ _ =>
            throw ExecutionException.errorNonPointerDereference(loc, v)

      case ast.Record(fields, loc)             => ???
      case ast.FieldAccess(record, field, loc) => ???

  /** Execute a statement for its side effect */
  def execute(statement: ast.Stmt): Unit =
    statement match
      case block: ast.StmtInNestedBlock =>
        block match
          case ast.AssignStmt(left, right, loc)               => ???
          case ast.NestedBlockStmt(body, loc)                 => ???
          case ast.IfStmt(guard, thenBranch, elseBranch, loc) => ???
          case ast.WhileStmt(guard, block, loc)               => ???
          case ast.OutputStmt(expr, loc)                      => ???

      case block: ast.Block =>
        block match
          case ast.NestedBlockStmt(body, loc)          => ???
          case ast.FunBlockStmt(vars, stmts, ret, loc) => ???
      case ast.ReturnStmt(expr, loc) => ???
      case ast.VarStmt(decls, loc)   => ???

  def declare(declaration: ast.Decl): Unit =
    declaration match
      case i @ ast.IdentifierDecl(name, loc) =>
        localScopes =
          localScopes.head + (name -> newVar(name)) :: localScopes.tail
      case f @ ast.FunDecl(name, params, block, loc) =>
        globalScope = globalScope + (name -> Function(f))

case class ReturnException(value: Value) extends Exception

case class ExecutionException(message: String, loc: Loc)
    extends ProgramException(message):
  override def format(reporter: Reporter): String =
    reporter.formatError("execution", message, loc)

object ExecutionException:
  def errorUndefined(name: String, loc: Loc): ExecutionException =
    ExecutionException(s"Variable $name used before definition", loc)

  def errorMissingMainFunction(program: ast.Program): ExecutionException =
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

  def errorNonIntReturn(fun: ast.FunDecl): ExecutionException =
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

  def errorNotAssignableExpression(expr: ast.Expr): ExecutionException =
    ExecutionException(s"Expression is not assignable ($expr)", expr.loc)

  def errorInvalidArgumentList(
    loc: Loc,
    fun: ast.FunDecl,
    actual: Int
  ): ExecutionException =
    ExecutionException(
      s"Invalid argument list: expected ${fun.params.size}, got: $actual",
      loc
    )

  def errorDivByZero(loc: Loc): ExecutionException =
    ExecutionException(s"Division by zero", loc)
