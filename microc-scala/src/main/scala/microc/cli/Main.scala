package microc.cli

import mainargs._
import microc.util.CharacterSets.NL

import java.io._

object Main {

  @main(doc = "Print version and exit")
  def version(): Int = {
    import buildinfo.BuildInfo
    println(s"${BuildInfo.name} ${BuildInfo.version} (${BuildInfo.gitCommit})")
    0
  }

  @main(doc = "Export uc program AST as JSON")
  def `export`(
      @arg(doc = "Output filename")
      output: Option[String],
      @arg(doc = "Indent (number of spaces)")
      indent: Int = 2,
      @arg(positional = true)
      program: Option[String]
  ): Int = {
    val in = program.map(new FileInputStream(_)).getOrElse(System.in)
    val out = output.map(new FileOutputStream(_)).getOrElse(System.out)

    new ExportAction(in, out, program, Some(indent)).run()
  }

  @main(doc = "Run uc program")
  def run(
      @arg(doc = "Convert input/output ASCII")
      ascii: Flag,
      @arg("output-retval", doc = "Output return value from main and return 0")
      outputRetval: Flag,
      @arg("input-file", doc = "Input from file")
      inputFile: Option[String],
      @arg(doc = "Input from command line")
      input: List[Int],
      @arg(positional = true)
      program: String,
      @arg(doc = "Args to main function")
      args: Leftover[Int]
  ): Int = {
    val programInput = new FileInputStream(program)
    val stdin = inputFile match {
      case Some(file) => new FileReader(file)
      case None => {
        if (input.nonEmpty) {
          val s = input.mkString(NL)
          new StringReader(s)
        } else {
          new InputStreamReader(System.in)
        }
      }
    }

    new RunAction(programInput, program, ascii.value, outputRetval.value, stdin, args.value.toList).run()
  }

  @main(doc = "Type uc program")
  def `type`(
      @arg(positional = true)
      program: String,
      @arg(doc = "Extra debug output")
      verbose: Flag
  ): Int = {
    val programInput = new FileInputStream(program)

    new TypeAction(programInput, program, verbose.value).run()
  }

  def main(args: Array[String]): Unit = ParserForMethods(this).runEither(args.toSeq) match {
    case Left(msg) =>
      System.err.println(msg)
      System.exit(1)
    case Right(exit: Int) =>
      System.exit(exit)
    case Right(e) =>
      sys.error(s"Unknown return value: $e")
  }

}
