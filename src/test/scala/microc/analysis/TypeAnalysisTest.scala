package microc.analysis

import microc.analysis.Type.{DeclarationType, FunctionType, PointerType}
import microc.ast.Program
import microc.parser.LLParser
import microc.{ast, parser}
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.should.Matchers

class TypeAnalysisTest extends AnyFreeSpec with Matchers:

  // ⟦f(x[1:4],g[1:7]){...}:[1:2]⟧ = µt3.(t2,t3) -> t1
  // ⟦x[1:4]⟧ = t2
  // ⟦g[1:7]⟧ = (t2,µt3.(t2,t3) -> t1) -> t1
  //
  // exit: 0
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
    
    "funrec" in {
      
    }
  }

  "unification" - {}

  "constraints" - {}

  "printing" - {}

  case class File(content: String, program: Program, declarations: Declarations)
  def toFile(source: String): File =
    val parser = new LLParser
    val program = parser.parseProgram(source)
    val declarations = new SemanticAnalysis().analyze(program)
    File(source, program, declarations)
