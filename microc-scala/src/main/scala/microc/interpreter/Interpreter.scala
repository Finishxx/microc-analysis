package microc.interpreter

import microc.ast.{
  DirectFieldWrite,
  DirectWrite,
  IndirectFieldWrite,
  IndirectWrite,
  Loc
}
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
  case Record(fields: Map[String, Variable])
  case VariableReference(variable: Variable)

  override def toString: String =
    this match
      case Number(value)           => value.toString
      case Function(decl)          => decl.name
      case Null                    => "null"
      case HeapPointer(allocation) => allocation.id.toString
      case VarPointer(variable)    => s"& ${variable.name}"
      case Record(fields) =>
        fields
          .map(f => s"${f._1}:${f._2.value.getOrElse("undefined")}")
          .mkString("{", ",", "}")
      case VariableReference(variable) =>
        variable.value.map(_.toString).getOrElse("undefined")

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

  extension (scopes: List[LocalScope])
    /** Searches the top scope and throws an exception if it can't find it */
    def getOrThrow(name: String, loc: Loc)(onFind: Variable => Unit): Unit =
      scopes.head.get(name) match
        case Some(variable) => onFind(variable)
        case None           => throw errorUndefined(name, loc)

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
        localScopes = Map.empty :: List.empty
        for fun <- program.funs do declare(fun)

        val mainCallLoc = main.loc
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
              case (Number(_), Number(0)) => throw errorDivByZero(loc)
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
              case (Null, Null)           => Number(1)
              case (VarPointer(_), Null)  => Number(0)
              case (Null, VarPointer(_))  => Number(0)
              case (HeapPointer(_), Null) => Number(0)
              case (Null, HeapPointer(_)) => Number(0)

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
                value match
                  case Number(_) =>
                    // Pop stack frame
                    localScopes = localScopes.tail
                    return value
                  case _ => throw errorNonIntReturn(funDecl)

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
            throw errorUndefined(id.name, loc)

      // TODO: Does not work well with deref into assignment...
      case ast.Deref(pointer, loc) =>
        evaluate(pointer) match
          case HeapPointer(allocation) => allocation.value
          case VarPointer(variable) =>
            variable.value match
              case Some(value) => value
              case None        => throw errorUninitializedReference(loc)
          case Null  => throw errorNullDereference(pointer.loc)
          case else_ => throw errorNonPointerDereference(loc, else_)

      case ast.Record(fields, loc) =>
        val evaluatedFields = fields.map(f =>
          evaluate(f.expr) match
            case Record(_) => throw errorRecordNestedFields(f.expr.loc)
            case else_     => newVar(f.name, Some(else_))
        )
        Record(evaluatedFields.map(v => v.name -> v).toMap)

      case ast.FieldAccess(record, field, loc) =>
        evaluate(record) match
          case r @ Record(fields) =>
            fields.get(field) match
              case Some(variable) => variable.value.get
              case None =>
                throw errorNonExistingFieldAccess(record.loc, field, r)
          case else_ => throw errorNonRecordFieldAccess(loc, else_)

  /** Execute a statement for its side effect */
  private def execute(statement: ast.Stmt): Unit =
    statement match
      case block: ast.StmtInNestedBlock =>
        block match
          case ast.AssignStmt(left, right, loc) =>
            val rhs = evaluate(right)

            left match
              case DirectWrite(identifier) =>
                // Find the variable and write to it
                localScopes.getOrThrow(identifier.name, loc)(variable =>
                  variable.value = Some(rhs)
                )

              case IndirectWrite(deref) =>
                // Inspect a pointer and write to it
                evaluate(deref.pointer) match
                  case HeapPointer(allocation) => allocation.value = rhs
                  case VarPointer(variable)    => variable.value = Some(rhs)
                  case Null => throw errorNullDereference(deref.loc)
                  case else_ =>
                    throw errorNonPointerDereference(deref.pointer.loc, else_)

              case DirectFieldWrite(identifier, field, l) =>
                // Get variable
                localScopes.getOrThrow(identifier.name, loc)(variable =>
                  // Write into the variable's record value
                  variable.value match
                    case None => throw errorUninitializedReference(loc)
                    case Some(value) =>
                      value match
                        case r @ Record(fields) =>
                          fields.get(field) match
                            case Some(fieldVar) => fieldVar.value = Some(rhs)
                            case None =>
                              throw errorNonExistingFieldAccess(l, field, r)
                        case else_ =>
                          throw errorNonRecordFieldAccess(loc, else_)
                )

              case IndirectFieldWrite(deref, field, l) =>
                // Get record value from the pointer
                val record = evaluate(deref.pointer) match
                  case HeapPointer(allocation) => allocation.value

                  case VarPointer(variable) =>
                    variable.value.getOrElse(
                      throw errorUndefined(variable.name, loc)
                    )
                  case Null => throw errorNullDereference(deref.loc)
                  case else_ =>
                    throw errorNonPointerDereference(deref.pointer.loc, else_)

                // Access the record
                record match
                  case r @ Record(fields) =>
                    fields.get(field) match
                      case Some(fieldVar) => fieldVar.value = Some(rhs)
                      case None =>
                        throw errorNonExistingFieldAccess(l, field, r)
                  case else_ => throw errorNonRecordFieldAccess(loc, record)

              case _ => throw errorNotAssignableExpression(left)

          case ast.NestedBlockStmt(body, loc) => body.foreach(execute)
          case ast.IfStmt(guard, thenBranch, elseBranch, loc) =>
            evaluate(guard) match
              case Number(0) => elseBranch.foreach(execute)
              case Number(_) => execute(thenBranch)
              case else_     => throw errorNonIntCondition(loc, else_)

          case ast.WhileStmt(guard, block, loc) =>
            while evaluate(guard) match
                case Number(0) => false
                case Number(_) => true
                case else_     => throw errorNonIntCondition(loc, else_)
            do execute(block)

          case ast.OutputStmt(expr, loc) =>
            evaluate(expr) match
              case Number(num) =>
                try stdout.append(s"$num\n")
                catch case cause: Throwable => errorIO(loc, cause)
              case else_ => throw errorNonIntOutput(loc, else_)

      case block: ast.Block =>
        block match
          case ast.NestedBlockStmt(body, loc) =>
            body.foreach(execute)
          case ast.FunBlockStmt(vars, stmts, ret, loc) =>
            // Function call takes care of the scope
            vars.foreach(execute)
            stmts.foreach(execute)
            execute(ret)

      case ast.ReturnStmt(expr, loc) => throw ReturnException(evaluate(expr))
      case ast.VarStmt(decls, loc)   => decls.foreach(declare)

  private def declare(declaration: ast.Decl): Unit =
    declaration match
      case i @ ast.IdentifierDecl(name, loc) =>
        localScopes =
          localScopes.head + (name -> newVar(name)) :: localScopes.tail
      case f @ ast.FunDecl(name, params, block, loc) =>
        globalScope = globalScope + (name -> Function(f))

/** Used to return a value from a function */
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

  def errorNonExistingFieldAccess(
    loc: Loc,
    field: String,
    record: Record
  ): ExecutionException =
    ExecutionException(
      s"Non-existing field ($field) access in ${record.toString}",
      loc
    )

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
