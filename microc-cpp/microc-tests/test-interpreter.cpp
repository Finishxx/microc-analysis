#include <gtest/gtest.h>

#include <memory>
#include <sstream>
#include <utility>

#include "interpreter.h"
#include "parser.h"
#include "tests.h"

namespace microc {

struct TestIO : public IO {
  explicit TestIO(std::string&& in) : sin{in}, IO(sout, sin, false) {}
  std::stringstream sout;
  std::istringstream sin;
};

using ProgramValue = std::variant<i32, InterpreterError>;

class TestResult {
 public:
  std::string output;
  std::string input;

  TestResult(std::string&& output, std::string&& input, ProgramValue value)
      : output(std::move(output)),
        input(std::move(input)),
        result_{std::move(value)} {}

  i32 value() { return std::get<i32>(result_); }
  InterpreterError error() { return std::get<InterpreterError>(result_); }
  const char* error_msg() { return error().what(); }

 private:
  ProgramValue result_;
};

TestResult runChecked(const char* code, std::vector<int>&& args = {},
                      std::string&& sin = "") {
  auto p = parse_program(code);
  TestIO io{std::move(sin)};
  try {
    auto v = interpret(*p, args, io);
    std::string in(std::istreambuf_iterator<char>(io.sin), {});
    return {io.sout.str(), std::move(in), v};
  } catch (InterpreterError const& e) {
    return {io.sout.str(), "", e};
  }
}

i32 run(const char* code, std::vector<int>&& args = {}) {
  return runChecked(code, std::move(args)).value();
}

// TODO: 4. remove once you have an implementation
#undef TEST
#define TEST(x, y) void test##_##x##_##y()

TEST(Interpreter, FortyTwo) {
  auto v = run("main() { return 42; }");

  ASSERT_EQ(42, v);
}

TEST(Interpreter, BinaryExpressio) {
  auto v = run("main() { return 1932/2/23; }");

  ASSERT_EQ(42, v);
}

TEST(Interpreter, ComparisonExpression) {
  auto v = run("main() { return 42 == 42; }");

  ASSERT_EQ(1, v);

  v = run("main() { return 42 > 42; }");

  ASSERT_EQ(0, v);
}

TEST(Interpreter, FunCall1) {
  auto v =
      run("f(z) {\n"
          "  return z + 1;\n"
          "}\n"
          "\n"
          "main(x, y) {\n"
          "  return f(f(x) + f(y));\n"
          "}",
          {1, 2});

  ASSERT_EQ(6, v);
}

TEST(Interpreter, InvalidNumberOfArguments) {
  auto r = runChecked("main(x, y) { return x; }", {1, 2, 3});

  ASSERT_STREQ("Invalid argument list: expected 2, got: 3 at [1:1]",
               r.error_msg());
}

TEST(Interpreter, InvalidNumberOfArguments2) {
  auto r = runChecked(
      "f(x, y) { \n"
      "  return x + y; \n"
      "} \n"
      "\n"
      "main() { \n"
      "  return f(1); \n"
      "} \n");

  ASSERT_STREQ("Invalid argument list: expected 2, got: 1 at [6:11]",
               r.error_msg());
}

TEST(Interpreter, DirectAssign) {
  auto r =
      run("main() {\n"
          "  var x, y;\n"
          "  x = 21;\n"
          "  y = x + 21;\n"
          "  return y;\n"
          "}");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, IndirectAssign) {
  auto r =
      run("main() {\n"
          "  var x, y, z;\n"
          "  x = 1;\n"
          "  y = &x;\n"
          "  z = &y;\n"
          "  **z = 42;\n"
          "  return x+*y+**z;\n"
          "}");

  ASSERT_EQ(126, r);
}

TEST(Interpreter, IndirectAssign2) {
  auto r =
      run("main() {\n"
          "  var x, y;\n"
          "  x = 1;\n"
          "  y = f(&x);\n"
          "  return x;\n"
          "}\n"
          "\n"
          "f(x) {\n"
          "  *x = 42;\n"
          "  return 0;\n"
          "}");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, BasicRecursion) {
  auto r =
      run("f(n) {\n"
          "  var r;\n"
          "  if (n == 0) {\n"
          "    r = 1;\n"
          "  } else {\n"
          "    r = n * f(n - 1);\n"
          "  }\n"
          "  return r;\n"
          "}"
          "\n"
          "main() {\n"
          " return f(5);\n"
          "}");

  ASSERT_EQ(120, r);
}

TEST(Interpreter, BasicRecord) {
  auto r =
      run("main() {\n"
          "  var r;\n"
          "  r = { x: 1, y: 41};\n"
          "  return r.x + r.y;\n"
          "}");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, MissingRecordField) {
  auto r = runChecked(
      "main() {\n"
      "  var r;\n"
      "  r = { x: 1 };\n"
      "  r.y = 42;\n"
      "  return r.x;\n"
      "}",
      {});

  ASSERT_STREQ("Non-existing field (y) access in {x:1} at [4:4]",
               r.error_msg());
}

TEST(Interpreter, NonRecordAccess) {
  auto r = runChecked(
      "main() {\n"
      "  var r;\n"
      "  r = 1;\n"
      "  return r.x;\n"
      "}",
      {});

  ASSERT_STREQ("Non-record (1) field access at [4:11]", r.error_msg());
}

TEST(Interpreter, CopyRecords) {
  auto r =
      run("main() {\n"
          "  var a,b;\n"
          "  a = { n:1 };\n"
          "  b = a;\n"
          "  b.n = 2;\n"
          "  return a.n + b.n;\n"
          "}");

  ASSERT_EQ(3, r);
}

TEST(Interpreter, DivideByZero) {
  auto r = runChecked("main() { return 1/0; }");

  ASSERT_STREQ("Division by zero at [1:18]", r.error_msg());
}

TEST(Interpreter, PointerComparison) {
  auto r = run("main() { var x; x = null; return x == null; }");

  ASSERT_EQ(1, r);
}

TEST(Interpreter, PointerComparison2) {
  auto r = run("main() { var x, y, z; x=1; y = &x; z = &x; return y == z; }");

  ASSERT_EQ(1, r);
}

TEST(Interpreter, PointerComparison3) {
  auto r = run("main() { var x, y; x = alloc null; y = x; return x == y; }");

  ASSERT_EQ(1, r);
}

TEST(Interpreter, Deref) {
  auto r = run("main() { var x; x = alloc null; *x = 42; return *x; }");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, NullPointerDeref) {
  auto r = runChecked("main() { var x; x = null; *x = 42; return 0; }");

  ASSERT_STREQ("Null-pointer pointer dereference at [1:27]", r.error_msg());
}

TEST(Interpreter, TwoPointers) {
  auto r =
      run("main() {\n"
          "  var x, y, z;\n"
          "  x = 43;\n"
          "  y = &x;\n"
          "  z = &y;\n"
          "  **z = *y - 1;\n"
          "  return x;\n"
          "}");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, ReturnNonIntFromMain) {
  auto r = runChecked("main() { var x; x = 1; return &x; }");

  ASSERT_STREQ("Non-integer return from function main at [1:31]",
               r.error_msg());
}

TEST(Interpreter, NonPointerAccess) {
  auto r = runChecked(
      "main() {\n"
      "  var r;\n"
      "  r = 1;\n"
      "  (*r).x = 41;\n"
      "  return r.x;\n"
      "}");

  ASSERT_STREQ("Non-pointer (1) pointer dereference at [4:5]", r.error_msg());
}

TEST(Interpreter, DirectFieldAssign) {
  auto r =
      run("main() {\n"
          "  var r;\n"
          "  r = { x: 1 };\n"
          "  r.x = 42;\n"
          "  return r.x;\n"
          "}");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, IndirectFieldAssign) {
  auto r =
      run("main() {\n"
          "  var r, s, t;\n"
          "  r = { x: 1 };\n"
          "  s = &r;\n"
          "  t = &s;\n"
          "  (**t).x = 42;\n"
          "  return r.x;\n"
          "}");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, NestedRecords) {
  auto r =
      run("main() {\n"
          "  var r, s;\n"
          "  r = { a: 1 };\n"
          "  s = { a: &r, b: 2 };\n"
          "  (*(s.a)).a = 40 + s.b;\n"
          "  return r.a;\n"
          "}");

  ASSERT_EQ(42, r);
}

TEST(Interpreter, AssignToRecords) {
  auto r =
      run("main() {\n"
          "  var r,s;\n"
          "  r = { a: null, b: null };\n"
          "  s = { c: 1 };\n"
          "  r.a = &s;\n"
          "  r.b = &s;\n"
          "  s.c = 2;\n"
          "  return (*(r.a)).c + (*(r.b)).c;\n"
          "}");

  ASSERT_EQ(4, r);
}

TEST(Interpreter, RecordsCopy) {
  auto r = runChecked(
      "main() {\n"
      "  var a,b,c,d;\n"
      "  a = { n:1 };\n"
      "  b = { m: &a };\n"
      "  c = b;\n"
      "  d = a;\n"
      "  d.n = 2;\n"
      "  (*b.m).n = 3;\n"
      "  (*c.m).n = 4;\n"
      "  output a.n;\n"
      "  output (*b.m).n;\n"
      "  output (*c.m).n;\n"
      "  output d.n;\n"
      "  return 0;\n"
      "}");

  ASSERT_EQ(0, r.value());
  ASSERT_STREQ("4\n4\n4\n2\n", r.output.c_str());
}

TEST(Interpreter, RecordsWithFunctions) {
  auto r =
      run("inc(s) {\n"
          "  (*s).c = (*s).c + 1;\n"
          "  return *s;\n"
          "}\n"
          "\n"
          "new() {\n"
          "  return { c: 0, inc: inc };\n"
          "}\n"
          "\n"
          "main() {\n"
          "  var c, p;\n"
          "  c = new();\n"
          "  p = &c;\n"
          "  return ((((c.inc)(p)).inc)(p)).c;\n"
          "}");

  ASSERT_EQ(2, r);
}

TEST(Interpreter, IO) {
  auto r = runChecked(
      "main() {\n"
      "  var x, y;\n"
      "  x = input;\n"
      "  y = input;\n"
      "  output x + y;\n"
      "  return 0;\n"
      "}",
      {}, "1\n2\n3\n");

  ASSERT_EQ(0, r.value());
  ASSERT_STREQ("\n3\n", r.input.c_str());
}

TEST(Interpreter, UnncessaryComplicatedFun) {
  auto r = runChecked(
      "foo(p,x) {\n"
      "  var f,q;\n"
      "  if (*p == 0) {\n"
      "    f = 1;\n"
      "  } else {\n"
      "    q = alloc 0;\n"
      "    *q = (*p)-1;\n"
      "    f = (*p)*(x(q,x));\n"
      "  }\n"
      "  return f;\n"
      "}\n"
      "\n"
      "main() {\n"
      "  var n,r;\n"
      "  n = input;\n"
      "  if (n == -1) r = 0; else r = foo(&n, foo);\n"
      "  return r;\n"
      "}",
      {}, "5\n");

  ASSERT_EQ(120, r.value());
}

TEST(Interpreter, While1) {
  auto r =
      run("fac(n) {\n"
          "  var x;\n"
          "  x = 1;\n"
          "  while (n > 0) {\n"
          "    x = x * n;\n"
          "    n = n - 1;\n"
          "  }\n"
          "\n"
          "  return x;\n"
          "}\n"
          "\n"
          "main() {\n"
          "  return fac(5);\n"
          "}");

  ASSERT_EQ(120, r);
}

TEST(Interpreter, While2) {
  auto r =
      run("sum(n) {\n"
          "  var x;\n"
          "  x = 0;\n"
          "  while (n > 0) {\n"
          "    x = x + 1;\n"
          "    n = n - 1;\n"
          "  }\n"
          "\n"
          "  return x;\n"
          "}\n"
          "\n"
          "main() {\n"
          "  return sum(50000);\n"
          "}");

  ASSERT_EQ(50000, r);
}

TEST(Interpreter, Alloc) {
  auto r =
      run("main() {\n"
          "  var x,y,z;\n"
          "  x = alloc 1;\n"
          "  y = &x;\n"
          "  z = &y;\n"
          "  ***z = **y + *x;\n"
          "  return *x;\n"
          "}");

  ASSERT_EQ(2, r);
}

int fac(int n) {
  int r = 1;
  while (n > 0) {
    r *= n--;
  }
  return r;
}

TEST(Interpreter, RecursiveFactorial) {
  auto r =
      run("fac(n) {\n"
          "  var x;\n"
          "  if (n == 0) {\n"
          "    x = 1;\n"
          "  } else {\n"
          "    x = n * fac(n - 1);\n"
          "  }\n"
          "  return x;\n"
          "}\n"
          " \n"
          "main() {\n"
          "  return fac(20);\n"
          "}");

  ASSERT_EQ(fac(20), r);
}

int fib(int n) {
  int a = 0;
  int b = 1;

  while (n-- > 0) {
    int t = a;
    a = b;
    b += t;
  }

  return a;
}

TEST(Interpreter, RecursiveFibonacci) {
  auto r =
      run("fib(n) {\n"
          "  var r;\n"
          "  if (n > 1) {\n"
          "      r = fib(n - 2) + fib(n - 1);\n"
          "  } else {\n"
          "      r = n;\n"
          "  }\n"
          "  return r;\n"
          "}\n"
          "\n"
          "main() {\n"
          "   return fib(20);\n"
          "}");

  ASSERT_EQ(fib(20), r);
}

TEST(Interpreter, MapInc) {
  auto r = runChecked(
      "not_end(l) {\n"
      "  var x;\n"
      "  if (l == null) { \n"
      "    x=0; \n"
      "  } else { \n"
      "    x=1; \n"
      "  }\n"
      "  return x;\n"
      "}\n"
      "map(l, f) {\n"
      "  var xs,g,h;\n"
      "  xs=l;\n"
      "  while (not_end(xs)) {\n"
      "    h=(*xs).h;\n"
      "    h=f(h);\n"
      "    (*xs).h=h;\n"
      "    output (*xs).h;\n"
      "    xs=(*xs).t;\n"
      "  }\n"
      "  return null;\n"
      "}\n"
      "foo(x) {\n"
      "  return x+1;\n"
      "}\n"
      "main() {\n"
      "  var h,t,n,z;\n"
      "  t = null;\n"
      "  n = 42;\n"
      "  while (n>0) {\n"
      "    n = n-1;\n"
      "    h = alloc {h: n, t: t};\n"
      "    t = h;\n"
      "  }\n"
      "  z = map(h,foo);\n"
      "  return 0;\n"
      "}");

  ASSERT_EQ(0, r.value());

  std::string out;
  for (int i = 1; i <= 42; ++i) {
    out += std::to_string(i) + '\n';
  }

  ASSERT_STREQ(out.c_str(), r.output.c_str());
}

}  // namespace microc
