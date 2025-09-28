package microc.ast

trait Loc extends Ordered[Loc]:
  def line: Int
  def col: Int

  override def toString: String = s"[$line:$col]"

/**
 * A source code location of an AST node.
 *
 * @param line
 *   The line number.
 * @param col
 *   The column number.
 */
case class CodeLoc(line: Int, col: Int) extends Loc:
  override def toString: String = s"$line:$col"
  
  override def compare(that: Loc): Int =
    val d = this.line - that.line
    if d == 0 then this.col - that.col else d

enum BinaryOperator2(val operator: String):

  override def toString: String = operator

  case Plus extends BinaryOperator2("+")
  case Minus extends BinaryOperator2("-")
  case Times extends BinaryOperator2("*")
  case Divide extends BinaryOperator2("/")
  case Equal extends BinaryOperator2("==")
  case GreaterThan extends BinaryOperator2(">")

object BinaryOperator2:
  def apply(s: String): BinaryOperator2 =
    BinaryOperator2.values.find(_.operator == s).getOrElse(throw MatchError(s))

enum BinaryOperator3:
  def apply(s: String): BinaryOperator3 =
    BinaryOperator3.valueOf(s) // Throws different exception than BinaryOperator

  // toString is automatic
  case +
  case -
  case *
  case /
  case ==
  case >

/** A binary operator */
sealed trait BinaryOperator

object BinaryOperator:
  def apply(s: String): BinaryOperator = s match
    case "+"  => Plus
    case "-"  => Minus
    case "*"  => Times
    case "/"  => Divide
    case "==" => Equal
    case ">"  => GreatThan

case object Plus extends BinaryOperator:
  override def toString: String = "+"

case object Minus extends BinaryOperator:
  override def toString: String = "-"

case object Times extends BinaryOperator:
  override def toString: String = "*"

case object Divide extends BinaryOperator:
  override def toString: String = "/"

case object Equal extends BinaryOperator:
  override def toString: String = "=="

case object GreatThan extends BinaryOperator:
  override def toString: String = ">"

// ----------------------------------------------------------------------------
// BASE NODES
// ----------------------------------------------------------------------------

object AstNode:
  private val printer = AstPrinter()

/**
 * An AST node
 */
sealed abstract class AstNode:

  /**
   * The source code location of the AST node.
   *
   * @return
   *   a source code location.
   */
  def loc: Loc

  def children: Iterable[AstNode] = Iterable.empty

  def tree: Iterable[AstNode] = Iterable(this) ++ children.flatMap(_.tree)

  override def toString: String =
    AstNode.printer.print(this) + s"$loc"

sealed trait Expr extends AstNode

sealed trait Stmt extends AstNode

sealed trait Decl extends AstNode:
  def name: String

/**
 * A statement in a nested block.
 *
 * It cannot be a declaration or a return.
 */
sealed trait StmtInNestedBlock extends Stmt

// ----------------------------------------------------------------------------
// EXPRESSIONS

// ----------------------------------------------------------------------------

/** Defines a null literal i.e. 0 */
case class Null(loc: Loc) extends Expr

/** Defines and initializes a number literal with given [[value]] */
case class Number(value: Int, loc: Loc) extends Expr

/** Defines an identifier */
case class Identifier(name: String, loc: Loc) extends Expr

/** Applies given [[operator]] to [[left]] and [[right]] operands */
case class BinaryOp(operator: BinaryOperator, left: Expr, right: Expr, loc: Loc)
    extends Expr:
  override def children: Iterable[AstNode] = List(left, right)

/** Calls [[targetFun]] with given [[args]] */
case class CallFuncExpr(targetFun: Expr, args: List[Expr], loc: Loc)
    extends Expr:
  override def children: Iterable[AstNode] = targetFun :: args

/**
 * Read of one integer from standard input.
 *
 * @param loc
 *   The source code location.
 */
case class Input(loc: Loc) extends Expr

/** Allocates [[expr]] on the heap and returns pointer to it */
case class Alloc(expr: Expr, loc: Loc) extends Expr:
  override def children: Iterable[AstNode] = List(expr)

/**
 * Variable reference used to create a pointer to a variable `id` (&id).
 *
 * @param id
 *   The target variable.
 * @param loc
 *   The source code location.
 */
case class VarRef(id: Identifier, loc: Loc) extends Expr:
  override def children: Iterable[AstNode] = List(id)

/**
 * Pointer dereference is used to dereference a pointer `p` (`*p`).
 *
 * @param pointer
 *   The pointer to dereference
 * @param loc
 *   The source code location
 */
case class Deref(pointer: Expr, loc: Loc) extends Expr:
  override def children: Iterable[AstNode] = List(pointer)

/** Record definition */
case class Record(fields: List[RecordField], loc: Loc) extends Expr:
  override def children: Iterable[AstNode] = fields

/** Defines record field with given [[name]] and [[expr]] */
case class RecordField(name: String, expr: Expr, loc: Loc) extends AstNode:
  override def children: Iterable[AstNode] = List(expr)

/**
 * Accessing a field of a record (x.y).
 *
 * @param record
 *   The expression that evaluates to a record value.
 * @param field
 *   The name of the field of the record.
 * @param loc
 *   The source code location.
 */
case class FieldAccess(record: Expr, field: String, loc: Loc) extends Expr:
  override def children: Iterable[AstNode] = List(record)

// ----------------------------------------------------------------------------
// STATEMENTS
// ----------------------------------------------------------------------------

/** Assigns [[right]] value to [[right]]. */
case class AssignStmt(left: Expr, right: Expr, loc: Loc)
    extends StmtInNestedBlock:
  override def children: Iterable[AstNode] = List(left, right)

/** Unused? */
case object DirectWrite:
  def unapply(expr: Expr): Option[Identifier] = expr match
    case x: Identifier => Some(x)
    case _             => None

/** Unused? */
case object IndirectWrite:
  def unapply(expr: Expr): Option[Deref] = expr match
    case x: Deref => Some(x)
    case _        => None

/** Unused? */
case object DirectFieldWrite:
  def unapply(expr: Expr): Option[(Identifier, String, Loc)] = expr match
    case FieldAccess(record: Identifier, field, loc) =>
      Some((record, field, loc))
    case _ => None

/** Unused? */
case object IndirectFieldWrite:
  def unapply(expr: Expr): Option[(Deref, String, Loc)] = expr match
    case FieldAccess(record: Deref, field, loc) => Some((record, field, loc))
    case _                                      => None

/** A block of statements */
sealed trait Block extends Stmt:
  def body: List[Stmt]

  override def children: Iterable[AstNode] = body

object Block:
  def unapply(that: Block): Option[List[Stmt]] = Some(that.body)

/**
 * Represents a block of statements surrounded by curly braces.
 *
 * {{{
 * {
 *   stmt_1
 *   stmt_2
 *   ...
 *   stmt_n
 * }
 * }}}
 *
 * @param body
 *   The list of statements in this block
 * @param loc
 *   The location
 */
case class NestedBlockStmt(body: List[StmtInNestedBlock], loc: Loc)
    extends Block
    with StmtInNestedBlock

/**
 * Represents a block of statements inside the function body.
 *
 * @param vars
 *   Variable definitions
 * @param stmts
 *   Statements between variable definitions and return.
 * @param ret
 *   Return definition
 * @param loc
 *   The location
 */
case class FunBlockStmt(
  // weird that there is basically a List[List[IdentifierDecl]] here...
  vars: List[VarStmt],
  stmts: List[StmtInNestedBlock],
  ret: ReturnStmt,
  loc: Loc
) extends Block:
  val body: List[Stmt] = vars ++ (stmts :+ ret)

/** Return statement which returns [[expr]] */
case class ReturnStmt(expr: Expr, loc: Loc) extends Stmt:
  override def children: Iterable[AstNode] = List(expr)

/**
 * If statement
 *
 * If [[guard]] != 0
 *   - takes [[thenBranch]]
 *   - and skips [[elseBranch]] if defined
 *
 * If [[guard]] == 0
 *   - skips [[thenBranch]]
 *   - and takes [[elseBranch]] if defined
 */
case class IfStmt(
  guard: Expr,
  thenBranch: StmtInNestedBlock,
  elseBranch: Option[StmtInNestedBlock],
  loc: Loc
) extends StmtInNestedBlock:
  override def children: Iterable[AstNode] =
    guard :: thenBranch :: elseBranch.map(x => List(x)).getOrElse(Nil)

/**
 * While statement.
 *
 * Takes [[block]] for as long as [[guard]] != 0. Skips [[block]] otherwise.
 */
case class WhileStmt(guard: Expr, block: StmtInNestedBlock, loc: Loc)
    extends StmtInNestedBlock:
  override def children: Iterable[AstNode] = List(guard, block)

/** Writes [[expr]] to the standard output */
case class OutputStmt(expr: Expr, loc: Loc) extends StmtInNestedBlock:
  override def children: Iterable[AstNode] = List(expr)

/**
 * Local variable declarations inside a function.
 *
 * @param decls
 *   The list of variable declarations.
 * @param loc
 *   The source code location.
 */
case class VarStmt(decls: List[IdentifierDecl], loc: Loc) extends Stmt:
  override def children: Iterable[AstNode] = decls

/** Declaration of an identifier with given [[name]] */
case class IdentifierDecl(name: String, loc: Loc) extends Decl

/** Function declaration with given [[name]], [[params]] and [[block]] */
case class FunDecl(
  name: String,
  params: List[IdentifierDecl],
  block: FunBlockStmt,
  loc: Loc
) extends Decl:
  override def toString: String = s"$name(${params.mkString(",")}){...}:$loc"

  override def children: Iterable[AstNode] = params :+ block

/**
 * The complete program.
 *
 * A program is just a list of functions. The `main` function is where the
 * execution begins.
 *
 * @param funs
 *   The list of functions.
 * @param loc
 *   The source code location.
 */
case class Program(funs: List[FunDecl], loc: Loc) extends AstNode:
  def mainFunOption: Option[FunDecl] =
    funs.find(_.name == "main")

  override def children: Iterable[AstNode] = funs

  def declarations: Iterable[Decl] = tree.collect { case x: Decl => x }
