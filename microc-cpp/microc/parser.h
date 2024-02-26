#pragma once

#include <functional>
#include <memory>
#include <variant>

#include "ast.h"
#include "lexer.h"

namespace microc {

template <astnode T>
using ParseResult = std::variant<ParseError, std::unique_ptr<T>>;

template <astnode T>
std::ostream &operator<<(std::ostream &os, microc::ParseResult<T> const &r) {
  std::visit([&os](auto const &arg) { os << arg; }, r);
  return os;
}

std::unique_ptr<AstProgram> parse_program(std::string_view code);

class Parser {
 public:
  explicit Parser(std::vector<Token> tokens) : tokens_{std::move(tokens)} {}

  std::unique_ptr<AstExpr> parse_expr() { return Expr(); }
  ParseResult<AstExpr> parseExprChecked() {
    try {
      return parse_expr();
    } catch (ParseError const &e) {
      return e;
    }
  }

  std::unique_ptr<AstStmt> parse_stmt() { return Stmt(); }
  ParseResult<AstStmt> parse_stmt_checked() {
    try {
      return parse_stmt();
    } catch (ParseError const &e) {
      return e;
    }
  }

  std::unique_ptr<AstProgram> parse_program() { return Program(); }
  ParseResult<AstProgram> parse_program_checked() {
    try {
      return parse_program();
    } catch (ParseError const &e) {
      return e;
    }
  }

  [[nodiscard]] bool at_the_end() const;

 private:
  // helpers
  std::unique_ptr<AstExpr> binary_op(
      std::unique_ptr<AstExpr> (Parser::*operand)(),
      std::initializer_list<TokenType> types);

  template <typename T>
  std::vector<std::unique_ptr<T>> rep(std::unique_ptr<T> (Parser::*elem)(),
                                      std::function<bool()> const &p_end);
  template <typename T>
  std::vector<T> repsep(T (Parser::*elem)(), TokenType sep, TokenType end);

  Token const &advance();
  Token const &peek();
  Token const &consume(TokenType expected, std::string const &msg);
  [[nodiscard]] TokenType const &peek_type(size_t nth = 0) const;

  [[noreturn]] static void error(std::string const &msg, Token const &t) {
    throw ParseError(msg, t.loc);
  }

  std::vector<Token> tokens_;
  size_t curr_ = 0;

  // grammar
  std::unique_ptr<AstExpr> AdditiveExpr();
  std::unique_ptr<AstExpr> MultiplicativeExpr();
  std::unique_ptr<AstExpr> UnaryExpr();
  std::unique_ptr<AstIdentifier> Identifier();
  std::unique_ptr<AstExpr> PostfixExpr();
  std::unique_ptr<AstExpr> PrimaryExpr();
  std::unique_ptr<AstExpr> EqualityExpr();
  std::unique_ptr<AstExpr> RelationalExpr();
  std::unique_ptr<AstExpr> Expr() { return EqualityExpr(); }
  std::unique_ptr<AstExpr> Number();
  std::unique_ptr<AstExpr> Paren();
  std::unique_ptr<AstExpr> Record();
  RecordField Field();
  std::unique_ptr<AstStmtInNestedBlock> Stmt();
  std::unique_ptr<AstStmtInNestedBlock> AssignmentStmt();
  std::unique_ptr<AstStmtInNestedBlock> OutputStmt();
  std::unique_ptr<AstStmtInNestedBlock> WhileStmt();
  std::unique_ptr<AstStmtInNestedBlock> IfStmt();
  std::unique_ptr<AstVarStmt> VarStmt();
  std::unique_ptr<AstReturnStmt> ReturnStmt();
  std::unique_ptr<AstFunBlockStmt> FunBlockStmt();

  std::unique_ptr<AstIdentifierDecl> IdentifierDecl();
  std::unique_ptr<AstFunDecl> FunDecl();
  std::unique_ptr<AstProgram> Program();
};

}  // namespace microc
