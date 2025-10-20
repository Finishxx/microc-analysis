package microc.cli

import microc.{ProgramException, ast}
import microc.ast.{AstNode, Loc, Program}
import microc.parser.LLParser
import microc.util.IOUtil.readAll
import microc.util.logger.{ConsoleLogger, Debug, NoopLogger}

import java.io.*

class TypeAction(
  program: InputStream,
  filename: String,
  verbose: Boolean
) extends Action:
  override def run(): Int =
    val parser = new LLParser
    val source = program.readAll()
    val reporter = new Reporter(source, Some(filename))

    try
      val program = parser.parseProgram(source)

      val logger =
        if verbose then new ConsoleLogger(System.out, Debug) else NoopLogger

      // TODO: implement the type analysis

      0
    catch
      case e: ProgramException =>
        System.err.println(e.format(reporter))
        1



def extractConstraints(program: ast.AstNode): List[TypeConstraint] = ???



// Expression??
// Type variable??
// Constraint??

/** [[left]] == [[right]] */
case class TypeConstraint(left: Type, right: Type)

enum Type:
  /** Concrete type */
  case Int
  /** Pointer to */
  case Pointer(to: Type)
  /** Function type */
  case Function(args: List[Type], ret: Type)
  /** Type variable of an expression */
  case ExpressionVariable(expr: ast.Expr)
  /** Function name, parameter, local variable */
  case IdentifierVariable(name: String, loc: Loc)

  // TODO: Maybe def isConcrete()?

// TODO: Finish implementation
enum UnificationError:
  case ConstructorError
  case ArityError