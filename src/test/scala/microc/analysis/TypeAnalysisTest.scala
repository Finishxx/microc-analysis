package microc.analysis

import microc.ast.{CodeLoc, Identifier, Null}
import microc.cli.Reporter
import microc.{ast, parser}
import microc.parser.LLParser
import microc.util.logger.{ConsoleLogger, Debug, NoopLogger}
import org.scalatest.matchers.should.Matchers
import org.scalatest.freespec.AnyFreeSpec

class TypeAnalysisTest extends AnyFreeSpec with Matchers:

  val funrecSource: String =
    """
      |f(x, g) {
      |   return f(x, f);
      | }
      |""".stripMargin

  val funrec: File = toFile(funrecSource)

  val derefSource: String =
    """
      |main() {
      |   var x;
      |   x = alloc 1;
      |   *x = 42;
      |   return *x;
      | }
      |""".stripMargin

  val deref: File = toFile(derefSource)

  val basicSource: String =
    """
      |f() {
      |   return 1;
      | }
      |""".stripMargin

  val basic: File = toFile(basicSource)

  "unification" - {}

  "constraints" - {}

  "printing" - {}

  def toFile(source: String): File =
    val parser = new LLParser
    val program = parser.parseProgram(source)
    val declarations = new SemanticAnalysis().analyze(program)
    File(source, declarations)
  case class File(content: String, declarations: Declarations)
