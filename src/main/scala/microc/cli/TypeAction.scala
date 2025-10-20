package microc.cli

import microc.parser.LLParser
import microc.util.IOUtil.readAll
import microc.util.logger.{ConsoleLogger, Debug, NoopLogger}
import microc.{ProgramException, ast}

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

// 0. Do SemanticAnalysis to get Identifier->Decl
// 1. Add singular terms - int
// 2. Go through the AST and do the unification

/** The result of the type analysis */
type Types = Map[ast.Decl, Type]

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
