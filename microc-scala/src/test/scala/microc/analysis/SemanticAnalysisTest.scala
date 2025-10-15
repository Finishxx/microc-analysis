package microc.analysis

import microc.MicrocSupport
import microc.ast.*
import munit.FunSuite
import munit.IgnoreSuite

// TODO: 2. enable tests
@IgnoreSuite
class SemanticAnalysisTest extends FunSuite with MicrocSupport:
  test("Basic test"):
    val Right(ds) = analyze(
      """
        | main() {
        |   var x;
        |   x = 42;
        |   return x;
        | }
        |""".stripMargin
    ) : @unchecked

    assertEquals(ds.size, 2)
    assertEquals(ds(Identifier("x", CodeLoc(4, 4))), IdentifierDecl("x", CodeLoc(3, 8)))
    assertEquals(ds(Identifier("x", CodeLoc(5, 11))), IdentifierDecl("x", CodeLoc(3, 8)))

  test("Identifier redefinition (function, function)"):
    assertEquals(
      analyze("""
                | f() {
                |   return 1;
                | }
                |
                | f() {
                |   return 2;
                | }
                |""".stripMargin),
      Left(List(SemanticError("identifier 'f' already declared (2:2)", CodeLoc(6, 2))))
    )

  test("Identifier redefinition (function, variable)"):
    assertEquals(
      analyze("""
                | f() {
                |   return 1;
                | }
                |
                | g() {
                |   var f;
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("identifier 'f' already declared (2:2)", CodeLoc(7, 8))))
    )

  test("Identifier redefinition (variable, variable)"):
    assertEquals(
      analyze("""
                | f() {
                |   var x,y,x;
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("identifier 'x' already declared (3:8)", CodeLoc(3, 12))))
    )

  test("Identifier redefinition (param, variable)"):
    assertEquals(
      analyze("""
                | f(x) {
                |   var y,x;
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("identifier 'x' already declared (2:4)", CodeLoc(3, 10))))
    )

  test("Uninitialized variable"):
    assertEquals(
      analyze("""
                | f() {
                |   var x;
                |   y = x;
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("identifier 'y' not declared", CodeLoc(4, 4))))
    )

  test("Duplicate field"):
    assertEquals(
      analyze("""
                | f() {
                |   var x;
                |   x = {a: 1, b: 2, a: 1};
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("duplicate field name 'a'", CodeLoc(4, 21))))
    )

  test("Assign to a function"):
    assertEquals(
      analyze("""
                | f() {
                |   var x;
                |   f = x;
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("cannot assign to a function", CodeLoc(4, 6))))
    )

  test("Assign to rvalue (int)"):
    assertEquals(
      analyze("""
                | f() {
                |   3 = 3;
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("cannot assign into rvalue 3[3:4]", CodeLoc(3, 6))))
    )

  test("Assign to rvalue (record)"):
    assertEquals(
      analyze("""
                | f() {
                |   {x:1}.x = 3;
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("cannot assign into rvalue {x:1}.x[3:9]", CodeLoc(3, 12))))
    )

  test("Nested records"):
    assertEquals(
      analyze("""
                | f() {
                |   var x;
                |   x = {a: {b: 1}};
                |   return 1;
                | }
                |""".stripMargin),
      Left(List(SemanticError("nested record are not allowed", CodeLoc(4, 9))))
    )

  // ------------------------------------------------------------------
  // HELPERS
  // ------------------------------------------------------------------

  def analyze(code: String): Either[List[SemanticError], Declarations] =
    try
      val analysis = new SemanticAnalysis
      val declarations = analysis.analyze(parseUnsafe(code))
      Right(declarations)
    catch
      case e: SemanticException => Left(e.errors)
