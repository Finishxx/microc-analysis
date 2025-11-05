package microc.cli

import microc.analysis.SemanticAnalysis
import microc.analysis.typeAnalysis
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
      val types = typeAnalysis(program, declarations)

      types match {
        case Left(value) =>
          ???
        case Right(types) =>
          types.foreach((decl, `type`) =>
            println(s"${decl.prettyPrint} = ${`type`.prettyPrint}")
          )
      }


      0
    catch
      case e: ProgramException =>
        System.err.println(e.format(reporter))
        1
