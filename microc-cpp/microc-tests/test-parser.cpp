#include <sstream>

#include "ast.h"
#include "parser.h"
#include "tests.h"

namespace microc {

#define EXPR_TEST(name, code)            \
  TEST(ParserExpr, name) {               \
    Parser p(Lexer::Tokenize(code));     \
    auto e = p.parseExprChecked();       \
    ASSERT_TRUE(p.at_the_end());         \
    ApprovalTests::Approvals::verify(e); \
  }

#define STMT_TEST(name, code)                                 \
  TEST(ParserStmt, name) {                                    \
    Parser p(Lexer::Tokenize(code));                          \
    ApprovalTests::Approvals::verify(p.parse_stmt_checked()); \
  }

#define PROG_TEST(name, code)                                    \
  TEST(ParserStmt, name) {                                       \
    Parser p(Lexer::Tokenize(code));                             \
    ApprovalTests::Approvals::verify(p.parse_program_checked()); \
  }

EXPR_TEST(AssociativityAndPosition, "1 + 2 * 3 * 4 + 5");
EXPR_TEST(Comment1, "42// 1 + 1");
EXPR_TEST(Comment2, "42// abc");
EXPR_TEST(Comment3, "1 + /* 2 */ 3 // abc");
EXPR_TEST(NegativeNumber, "-42");
EXPR_TEST(SubtractionFromNegative, "-42-1");
EXPR_TEST(DerefField, "*f.a.g");
EXPR_TEST(IndirectFieldRead, "(*f).a.g");
EXPR_TEST(Logical, "2 * (3 + 4) > 1 == 0");
EXPR_TEST(FunCall, "f(x)");
EXPR_TEST(NestedFunCall, "f(f(x), g(h(y)))");
EXPR_TEST(RecordFunCall, "{x: f}.x(y)");
EXPR_TEST(AllocNull, "alloc null");
EXPR_TEST(AllocRecord, "alloc {x: 1}");
EXPR_TEST(AllocArithExpr, "alloc 1+2*2");
EXPR_TEST(IndirectReadFromAllocRecord, "(*alloc {x: 1}).x");

STMT_TEST(IndirectFieldWrite, "*f.a.g = 1;");
STMT_TEST(DirectFieldWrite, "{ x:1 }.x = 2;");

STMT_TEST(OutputRecordField, "output { x:1 }.x;");
STMT_TEST(BlockWithRecords, "{ { x:1 }.x = 1; };");
STMT_TEST(WhileWithEmptyBlock, "while (x>0) {}");
STMT_TEST(NestedWhile, "while (x>0) while (y) output x+y;");
STMT_TEST(IfWithOutput, "if (x) output 1; else output 2;");
STMT_TEST(NestedIf, "if (x) if (b) c = 1; else d = 2; else r = 3;");
STMT_TEST(Blocks, "{{}}");
STMT_TEST(Blocks2, "{{{}{}}}");
STMT_TEST(Blocks3, "{{x = 1;}{y = 2;}}");

PROG_TEST(SimpleFunc,
          "f() {"
          "  return 1;"
          "}");

PROG_TEST(SimpleFuncWithVar,
          "f() {"
          "  var x;"
          "  return 1;"
          "}");

PROG_TEST(SimpleFuncWithMultipleVar,
          "f() {"
          "  var x, y;"
          "  var z;"
          "  return 1;"
          "}");

PROG_TEST(SimpleFuncWithEmptyBlock,
          "f() {"
          "  var x;"
          "  {}"
          "  return 1;"
          "}");
}  // namespace microc
