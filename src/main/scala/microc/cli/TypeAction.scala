package microc.cli

import microc.ProgramException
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
