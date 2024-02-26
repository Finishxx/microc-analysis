#include <string_view>
#include <utility>

#include "ast.h"
#include "parser.h"
#include "semantic.h"
#include "tests.h"

namespace microc {

using SemanticResult = std::variant<SemanticErrors, Declarations>;

std::pair<std::unique_ptr<AstProgram>, SemanticResult> semantic(
    std::string_view const& code) {
  auto p = parse_program(code);
  try {
    return std::make_pair(std::move(p), semantic_analysis(*p));
  } catch (SemanticErrors const& e) {
    return std::make_pair(std::move(p), e);
  }
}

std::vector<SemanticError> semanticErrors(std::string_view const& code) {
  auto const& [p, r] = semantic(code);

  EXPECT_TRUE(std::holds_alternative<SemanticErrors>(r));
  return std::get<SemanticErrors>(r).errors;
}

// TODO: 2. remove once you have an implementation
#undef TEST
#define TEST(x, y) void test##_##x##_##y()

TEST(Semantic, BasicTest) {
  auto const& [p, r] = semantic(
      "main() {\n"
      "  var x;\n"
      "  x = 42;\n"
      "  return x;\n"
      "}");

  EXPECT_TRUE(std::holds_alternative<Declarations>(r));
  auto const& decls = std::get<Declarations>(r);

  std::vector<std::pair<AstIdentifier, AstDecl*>> sorted_decls(decls.begin(),
                                                               decls.end());

  std::sort(
      sorted_decls.begin(), sorted_decls.end(),
      [](const auto& a, const auto& b) { return a.first.name < b.first.name; });

  ApprovalTests::Approvals::verify(sorted_decls);
}

TEST(Semantic, RedefinitionFunFun) {
  auto errors = semanticErrors(
      "f() {\n"
      "  return 1;\n"
      "}\n"
      "\n"
      "f() {\n"
      "  return 2;\n"
      "}");

  EXPECT_EQ(errors.size(), 1);
  EXPECT_EQ(errors[0].msg, "identifier 'f' already declared ([1:1])");
}

TEST(Semantic, RedefinitionFunVar) {
  auto errors = semanticErrors(
      "f() {\n"
      "  return 1;\n"
      "}\n"
      "\n"
      "g() {\n"
      "  var f;\n"
      "  return 1;\n"
      "}");

  EXPECT_EQ(errors.size(), 1);
  EXPECT_EQ(errors[0].msg, "identifier 'f' already declared ([1:1])");
}

TEST(Semantic, RedefinitionVarVar) {
  auto errors = semanticErrors(
      "f() {\n"
      "  var x,y,x,y,z;\n"
      "  return 1;\n"
      "}");

  EXPECT_EQ(errors.size(), 2);
  EXPECT_EQ(errors[0].msg, "identifier 'x' already declared ([2:7])");
  EXPECT_EQ(errors[1].msg, "identifier 'y' already declared ([2:9])");
}

TEST(Semantic, RedefinitionParamVar) {
  auto errors = semanticErrors(
      "f(x) {\n"
      "  var x,y,z;\n"
      "  return 1;\n"
      "}");

  EXPECT_EQ(errors.size(), 1);
  EXPECT_EQ(errors[0].msg, "identifier 'x' already declared ([1:3])");
}

TEST(Semantic, UndeclaredVar) {
  auto errors = semanticErrors(
      "f() {\n"
      "  x = 1;\n"
      "  return y;\n"
      "}");

  EXPECT_EQ(errors.size(), 2);
  EXPECT_EQ(errors[0].msg, "identifier 'x' not declared");
  EXPECT_EQ(errors[1].msg, "identifier 'y' not declared");
}

TEST(Semantic, DuplicateFields) {
  auto errors = semanticErrors(
      "f() {\n"
      "  var x;\n"
      "  x = {a: 1, b: 2, a: 3};\n"
      "  return 0;\n"
      "}");

  EXPECT_EQ(errors.size(), 1);
  EXPECT_EQ(errors[0].msg, "duplicate field name 'a'");
}

TEST(Semantic, BadAssignment) {
  auto errors = semanticErrors(
      "f() {\n"
      "  var x;\n"
      "  f = 1;\n"
      "  3 = 1;\n"
      "  &x = 1;\n"
      "  {x:1}.x = 1;\n"
      "  *x = 1;\n"
      "  x.y = 1;\n"
      "  *x.y = 1;\n"
      "  x.y = 1;\n"
      "  return 0;\n"
      "}");

  EXPECT_EQ(errors.size(), 4);
  EXPECT_EQ(errors[0].msg, "cannot assign to a function");
  EXPECT_EQ(errors[1].msg, "invalid assignment");
  EXPECT_EQ(errors[1].loc, (Loc{4, 5}));
  EXPECT_EQ(errors[2].msg, "invalid assignment");
  EXPECT_EQ(errors[2].loc, (Loc{5, 6}));
  EXPECT_EQ(errors[3].msg, "invalid assignment");
  EXPECT_EQ(errors[3].loc, (Loc{6, 11}));
}

TEST(Semantic, NestedRecords) {
  auto errors = semanticErrors(
      "f() {\n"
      "  var x;\n"
      "  x = {a: {b: 1}};\n"
      "  return 1;\n"
      "}");

  EXPECT_EQ(errors.size(), 1);
  EXPECT_EQ(errors[0].msg, "nested records are not allowed");
  EXPECT_EQ(errors[0].loc, (Loc{3, 8}));
}

}  // namespace microc
