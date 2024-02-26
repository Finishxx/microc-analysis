package microc.cli

import microc.ProgramException
import microc.analysis.{Declarations, SemanticAnalysis}
import microc.ast.Program
import microc.interpreter.Interpreter
import microc.parser.LLParser
import microc.util.CharacterSets.NL
import microc.util.IOUtil.InputStreamOpts
import microc.util.{ASCIIReader, ASCIIWriter}

import java.io._

class RunAction(
    program: InputStream,
    filename: String,
    ascii: Boolean,
    outpurRetval: Boolean,
    input: Reader,
    args: List[Int]
) extends Action {
  override def run(): Int = {
    val parser = new LLParser
    val source = program.readAll()
    val reporter = new Reporter(source, Some(filename))

    try {
      val program = {
        parser.parseProgram(source)
      }

      val declarations = new SemanticAnalysis().analyze(program)
      val stdout = createOutput
      val stdin = createInput
      val interpreter = new Interpreter(program, stdin, stdout)

      val status = interpreter.run(args)

      val retval = if (outpurRetval) {
        stdout.write(status.toString)
        stdout.write(NL)
        0
      } else {
        status
      }

      stdout.flush()

      retval
    } catch {
      case e: ProgramException =>
        System.err.println(e.format(reporter))
        1
    }
  }

  private def createOutput: Writer = {
    val out = new OutputStreamWriter(System.out)
    if (ascii) {
      new ASCIIWriter(out)
    } else {
      out
    }
  }

  private def createInput: Reader = {
    if (ascii) {
      new ASCIIReader(input)
    } else {
      input
    }
  }
}
