package microc.cli

import microc.analysis.{SemanticAnalysis, UnificationError, typeAnalysis}
import microc.analysis.UnificationError.*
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

      val declarations = new SemanticAnalysis().analyze(program)
      // println(declarations)
      val types = typeAnalysis(program, declarations)

      types match
        case Left(error) =>
          error match
            case ConstructorError(left, right, original) =>
              println(
                s"Unification constructor error when unifying ${original.left} = ${original.right}, where\nleft: ${left.prettyPrint}\nright: ${right.prettyPrint}!"
              )
            case ArityError(left, right, leftArity, rightArity, original) =>
              println(
                s"Unification arity error when unifying ${original.left} = ${original.right}, where\nleft:${left.prettyPrint} has arity $leftArity\nright:${right.prettyPrint} has $rightArity!"
              )
          1
        case Right(types) =>
          types.foreach((decl, `type`) =>
            println(s"${decl.prettyPrint} = ${`type`.prettyPrint}")
          )
          0

    catch
      case e: ProgramException =>
        System.err.println(e.format(reporter))
        1
