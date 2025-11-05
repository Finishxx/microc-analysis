package microc.analysis

import microc.analysis.Type.{DeclarationType, FunctionType, PointerType}
import microc.ast.{CodeLoc, Identifier, Null, Program}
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

  "type analysis" - {
    "basic" in {
      typeAnalysis(basic.program, basic.declarations) should be(
        Right(
          Map(
            DeclarationType(basic.program.funs.head) -> FunctionType(
              Nil,
              Type.Int
            )
          )
        )
      )
    }

    "deref" in {
      typeAnalysis(deref.program, deref.declarations) should be(
        Right(
          Map(
            DeclarationType(deref.program.funs.head) -> FunctionType(
              Nil,
              Type.Int
            ),
            DeclarationType(
              deref.program.funs.head.block.vars.head.decls.head
            ) -> PointerType(Type.Int)
          )
        )
      )
    }
  }

  "unification" - {}

  "constraints" - {}

  "printing" - {}

  def toFile(source: String): File =
    val parser = new LLParser
    val program = parser.parseProgram(source)
    val declarations = new SemanticAnalysis().analyze(program)
    File(source, program, declarations)
  case class File(content: String, program: Program, declarations: Declarations)
