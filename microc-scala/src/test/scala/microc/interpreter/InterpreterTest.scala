package microc.interpreter

import microc.ast.{CodeLoc, Program}
import microc.util.CharacterSets.NL
import microc.MicrocSupport
import munit.FunSuite

import java.io.{Reader, StringReader, StringWriter, Writer}
import scala.annotation.tailrec

// TODO: 4. enable tests
@munit.IgnoreSuite
class InterpreterTest extends FunSuite with MicrocSupport:

  test("basic") {
    assertEquals(
      run("main() { return 42; }"),
      Right(Result(42))
    )
  }

  test("basic expression") {
    assertEquals(
      run("main() { return 1932/2/23; }"),
      Right(Result(42))
    )
  }

  test("function calls 1") {
    assertEquals(
      run(
        """
          | f(z) {
          |   return z + 1;
          | }
          |
          | main(x, y) {
          |   return f(f(x) + f(y));
          | }
          |""".stripMargin,
        "",
        List(1, 2)
      ),
      Right(Result(6))
    )
  }

  test("invalid number of arguments when calling main") {
    assertEquals(
      run(
        """
          | main(x, y) {
          |   return x + y;
          | }
          |""".stripMargin,
        "",
        List(1, 2, 3)
      ),
      Left(
        ExecutionException(
          "Invalid argument list: expected 2, got: 3",
          CodeLoc(2, 2)
        )
      )
    )
  }

  test("invalid number of arguments (too little)") {
    assertEquals(
      run(
        """
          | f(x, y) {
          |   return x + y;
          | }
          |
          | main() {
          |   return f(1);
          | }
          |""".stripMargin
      ),
      Left(
        ExecutionException(
          "Invalid argument list: expected 2, got: 1",
          CodeLoc(7, 12)
        )
      )
    )
  }

  test("invalid number of arguments (too many)") {
    assertEquals(
      run(
        """
          | f(x, y) {
          |   return x + y;
          | }
          |
          | main() {
          |   return f(1, 2, 3);
          | }
          |""".stripMargin
      ),
      Left(
        ExecutionException(
          "Invalid argument list: expected 2, got: 3",
          CodeLoc(7, 12)
        )
      )
    )
  }

  test("direct assign") {
    assertEquals(
      run(
        """
          | main() {
          |   var x, y;
          |   x = 21;
          |   y = x + 21;
          |   return y;
          | }
          |""".stripMargin
      ),
      Right(Result(42))
    )
  }

  test("indirect assign") {
    assertEquals(
      run(
        """
          | main() {
          |   var x, y;
          |   x = 1;
          |   y = &x;
          |   *y = 42;
          |   return x;
          | }
          |""".stripMargin
      ),
      Right(Result(42))
    )
  }

  test("basic recursion") {
    assertEquals(
      run(
        """
          | f(n) {
          |   var r;
          |
          |   if (n == 0) {
          |     r = 1;
          |   } else {
          |     r = n * f(n - 1);
          |   }
          |   return r;
          | }
          |
          | main() {
          |   return f(5);
          | }
          |""".stripMargin
      ),
      Right(Result(120))
    )
  }

  test("return variable") {
    assertEquals(
      run("main() { var x; x = 42; return x; }"),
      Right(Result(42))
    )
  }

  test("return variable expression") {
    assertEquals(
      run("main() { var x, y; x = 43; y = 1; return x-y; }"),
      Right(Result(42))
    )
  }

  test("number comparison") {
    assertEquals(
      run("main() { var x, y; x = 1; y = 1; return x == y; }"),
      Right(Result(1))
    )
  }

  test("div by 0") {
    assertEquals(
      run(
        """
          |main() { 
          |  var x, y; 
          |  x = 42; 
          |  y = 0; 
          |  return x / y; 
          |}
          |""".stripMargin
      ),
      Left(ExecutionException("Division by zero", CodeLoc(6, 12)))
    )
  }

  test("pointer comparison 1") {
    assertEquals(
      run("main() { var x; x = null; return x == null; }"),
      Right(Result(1))
    )
  }

  test("pointer comparison 2") {
    assertEquals(
      run("main() { var x; x = alloc null; return *x == null; }"),
      Right(Result(1))
    )
  }

  test("pointer comparison 3") {
    assertEquals(
      run("main() { var x, y; x = alloc null; y = x; return x == y; }"),
      Right(Result(1))
    )
  }

  test("nested block") {
    assertEquals(
      run("""
            | main() {
            |   var x;
            |   x = 1;
            |   {
            |     x = x + 41;
            |   }
            |   return x;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("deref") {
    assertEquals(
      run("""
            | main() {
            |   var x;
            |   x = alloc null;
            |   *x = 42;
            |   return *x;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("null-pointer deref") {
    assertEquals(
      run("""
            | main() {
            |   var x;
            |   x = null;
            |   *x = 42;
            |   return *x;
            | }
            |""".stripMargin),
      Left(
        ExecutionException("Null-pointer pointer dereference", CodeLoc(5, 4))
      )
    )
  }

  test("basic pointer") {
    assertEquals(
      run("""
            | main() {
            |   var x, y;
            |   x = 43;
            |   y = &x;
            |   *y = *y - 1;
            |   return x;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("double pointer") {
    assertEquals(
      run("""
            | main() {
            |   var x, y, z;
            |   x = 43;
            |   y = &x;
            |   z = &y;
            |   **z = *y - 1;
            |   return x;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("return non-int from main") {
    assertEquals(
      run("""
            | main() {
            |   var x; 
            |   x = 1;
            |   return &x;
            | }
            |""".stripMargin),
      Left(
        ExecutionException(
          "Non-integer return from function main",
          CodeLoc(5, 11)
        )
      )
    )
  }

  test("uninitialized variable 1") {
    assertEquals(
      run("""
            | main() {
            |   var x; 
            |   return x;
            | }
            |""".stripMargin),
      Left(ExecutionException("Uninitialized variable", CodeLoc(4, 11)))
    )
  }

  test("uninitialized variable 2") {
    assertEquals(
      run("""
            | main() {
            |   var x;
            |   *x = 1;
            |   return x;
            | }
            |""".stripMargin),
      Left(ExecutionException("Uninitialized variable", CodeLoc(4, 5)))
    )
  }

  test("basic records") {
    assertEquals(
      run("""
            | main() {
            |   var r;
            |   r = { x: 1, y: 41};
            |   return r.x + r.y;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("missing field") {
    assertEquals(
      run("""
            | main() {
            |   var r;
            |   r = { x: 1 };
            |   r.y = 42;
            |   return r.x;
            | }
            |""".stripMargin),
      Left(
        ExecutionException(
          "Non-existing field (y) access in {x:1}",
          CodeLoc(5, 5)
        )
      )
    )
  }

  test("non-record access") {
    assertEquals(
      run("""
            | main() {
            |   var r;
            |   r = 1;
            |   return r.x;
            | }
            |""".stripMargin),
      Left(ExecutionException("Non-record (1) field access", CodeLoc(5, 12)))
    )
  }

  test("non-pointer access") {
    assertEquals(
      run("""
            | main() {
            |   var r;
            |   r = 1;
            |   (*r).x = 41;
            |   return r.x;
            | }
            |""".stripMargin),
      Left(
        ExecutionException("Non-pointer (1) pointer dereference", CodeLoc(5, 6))
      )
    )
  }

  test("direct field assign") {
    assertEquals(
      run("""
            | main() {
            |   var r;
            |   r = { x: 1 };
            |   r.x = 42;
            |   return r.x;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("indirect field assign") {
    assertEquals(
      run("""
            | main() {
            |   var r, s, t;
            |   r = { x: 1 };
            |   s = &r;
            |   t = &s;
            |   (**t).x = 42;
            |   return r.x;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("nested records") {
    assertEquals(
      run("""
            | main() {
            |   var r, s;
            |   r = { a: 1 };
            |   s = { a: &r, b: 2 };
            |   (*(s.a)).a = 40 + s.b;
            |   return r.a;
            | }
            |""".stripMargin),
      Right(Result(42))
    )
  }

  test("missing fields") {
    assertEquals(
      run("""
            | main() {
            |   var r;
            |   r = { a: 1 };
            |   r.b = 1;
            |   return r.b;
            | }
            |""".stripMargin),
      Left(
        ExecutionException(
          "Non-existing field (b) access in {a:1}",
          CodeLoc(5, 5)
        )
      )
    )
  }

  test("no nested records") {
    assertEquals(
      run(
        """
          | main() {
          |   var r1, r2;
          |   r1 = { a: 1 };
          |   r2 = { a: 1, b: r1 };
          |   return 0;
          | }
          |""".stripMargin
      ),
      Left(
        ExecutionException(
          "Nested records are not supported, use pointers",
          CodeLoc(5, 20)
        )
      )
    )
  }

  test("assign to records") {
    assertEquals(
      run("""
            | main() {
            |   var r,s;
            |   r = { a: null, b: null };
            |   s = { c: 1 };
            |   r.a = &s;
            |   r.b = &s;
            |   s.c = 2;
            |   return (*(r.a)).c + (*(r.b)).c;
            | }
            |""".stripMargin),
      Right(Result(4))
    )
  }

  test("records copy 1") {
    assertEquals(
      run("""
            | main() {
            |   var a,b;
            |   a = { n:1 };
            |   b = a;
            |   b.n = 2;
            |   output a.n;
            |   output b.n;
            |   return 0;
            | }
            |""".stripMargin),
      Right(Result(0, "1" + NL + "2"))
    )
  }

  test("records copy 2") {
    assertEquals(
      run("""
            | main() {
            |   var a,b,c,d;
            |   a = { n:1 };
            |   b = { m: &a };
            |   c = b;
            |   d = a;
            |   d.n = 2;
            |   (*b.m).n = 3;
            |   (*c.m).n = 4;
            |   output a.n;
            |   output (*b.m).n;
            |   output (*c.m).n;
            |   output d.n;
            |   return 0;
            | }
            |""".stripMargin),
      Right(Result(0, "4" + NL + "4" + NL + "4" + NL + "2"))
    )
  }

  test("records with functions") {
    assertEquals(
      run("""
            | inc(s) {
            |   (*s).c = (*s).c + 1;
            |   return *s;
            | }
            |
            | new() {
            |   return { c: 0, inc: inc };
            | }
            |
            | main() {
            |   var c, p;
            |   c = new();
            |   p = &c;
            |   return ((((c.inc)(p)).inc)(p)).c;
            | }
            |""".stripMargin),
      Right(Result(2))
    )
  }

  test("I/O") {
    assertEquals(
      run(
        """
          | main() {
          |   var x, y;
          |   x = input;
          |   y = input;
          |   output x + y;
          |   return 0;
          | }
          |""".stripMargin,
        input = "1" + NL + "2" + NL
      ),
      Right(Result(0, "3"))
    )
  }

  test("unnecessary complicated function") {
    assertEquals(
      run(
        """
          | foo(p,x) {
          |   var f,q;
          |   if (*p == 0) {
          |     f = 1;
          |   } else {
          |     q = alloc 0;
          |     *q = (*p)-1;
          |     f = (*p)*(x(q,x));
          |   }
          |   return f;
          | }
          |
          | main() {
          |   var n;
          |   n = input;
          |   return foo(&n, foo);
          |  }
          |""".stripMargin,
        "5" + NL
      ),
      Right(Result(120))
    )
  }

  test("while") {
    assertEquals(
      run("""
            | fac(n) {
            |   var x;
            |   x = 1;
            |   while (n > 0) {
            |     x = x * n;
            |     n = n - 1;
            |   }
            |
            |   return x;
            | }
            |
            | main() {
            |   return fac(5);
            | }
            |""".stripMargin),
      Right(Result(120))
    )
  }

  test("while 2") {
    assertEquals(
      run("""
            | sum(n) {
            |   var x;
            |   x = 0;
            |   while (n > 0) {
            |     x = x + 1;
            |     n = n - 1;
            |   }
            |
            |   return x;
            | }
            |
            | main() {
            |   return sum(50000);
            | }
            |""".stripMargin),
      Right(Result(50000))
    )
  }

  test("alloc") {
    assertEquals(
      run(
        """
          | main() {
          |   var x,y,z;
          |   x = alloc 1;
          |   y = &x;
          |   z = &y;
          |   ***z = **y + *x;
          |   return *x;
          | }
          |""".stripMargin
      ),
      Right(Result(2))
    )
  }

  test("main with params") {
    assertEquals(
      run(
        """
          | main(x,y) {
          |   return x + y;
          | }
          |""".stripMargin,
        mainArgs = List(1, 41)
      ),
      Right(Result(42))
    )
  }

  // ------------------------------------------------------------------
  // HELPERS
  // ------------------------------------------------------------------

  case class Result(ret: Int, stdout: String = "", stdin: String = "")

  def createInterpreter(
    program: Program,
    stdin: Reader,
    stdout: Writer
  ): Interpreter =
    new Interpreter(program, stdin, stdout)

  def run(
    code: String,
    input: String = "",
    mainArgs: List[Int] = Nil
  ): Either[ExecutionException, Result] =
    val stdout = new StringWriter()
    val stdin = new StringReader(input)
    val program = parseUnsafe(code)
    val interpreter = createInterpreter(program, stdin, stdout)

    @tailrec def readStdin(acc: StringBuilder = new StringBuilder): String =
      val c = stdin.read()
      if c != -1 then readStdin(acc.append(c))
      else acc.toString()

    try
      val status = interpreter.run(mainArgs)
      val unconsumedStdin = readStdin()
      Right(Result(status, stdout.toString.trim, unconsumedStdin))
    catch case e: ExecutionException => Left(e)
