#include "parser.h"

#include <algorithm>
#include <charconv>
#include <functional>
#include <memory>

#include "ast.h"
#include "lexer.h"
#include "microc.h"

namespace microc {

static i32 to_int(std::string_view str, Loc loc) {
  i32 result;

  auto [p, ec] = std::from_chars(str.data(), str.data() + str.size(), result);

  if (ec == std::errc::invalid_argument ||
      ec == std::errc::result_out_of_range) {
    throw ParseError(FMT("Bad number: " << std::string(str)), loc);
  }

  return result;
}

// Identifier = IDENTIFIER
std::unique_ptr<AstIdentifier> Parser::Identifier() {
  auto t = advance();
  if (t.type != TokenType::Identifier) {
    error(FMT("expected identifier, got '" << t << "'"), t);
  }
  return std::make_unique<AstIdentifier>(t.loc, std::string{t.val});
}

// Number = [ '-' ] NUMBER
std::unique_ptr<AstExpr> Parser::Number() {
  auto t = advance();
  if (t.type == TokenType::Number) {
    return std::make_unique<AstNumber>(t.loc, to_int(t.val, t.loc));
  } else if (t.type == TokenType::Minus) {
    auto num = consume(TokenType::Number, "expected a number");
    return std::make_unique<AstNumber>(t.loc, -1 * to_int(num.val, num.loc));
  } else {
    error(FMT("expected number, got '" << t.val << "'"), t);
  }
}

// Field = Id ':' Expr
RecordField Parser::Field() {
  auto id = Identifier();
  consume(TokenType::Colon, "expected ':' after field name");
  auto expr = Expr();
  return RecordField{std::move(id), std::move(expr)};
}

// Paren = '(' Expr ')'
std::unique_ptr<AstExpr> Parser::Paren() {
  consume(TokenType::LParen, "expected '('");
  auto expr = Expr();
  consume(TokenType::RParen, "expected ')' after expression");
  return expr;
}

// Record = '{' [ Field { ',' Field } ] '}'
std::unique_ptr<AstExpr> Parser::Record() {
  auto op = consume(TokenType::LBrace, "expected '{' for record definition");
  auto fields = repsep(&Parser::Field, TokenType::Comma, TokenType::RBrace);
  consume(TokenType::RBrace, "expected '}' after record definition");
  return std::make_unique<AstRecord>(op.loc, std::move(fields));
}

// PrimaryExpr = Number | Identifier | Record | Paren
std::unique_ptr<AstExpr> Parser::PrimaryExpr() {
  switch (peek_type()) {
    case TokenType::Minus:
    case TokenType::Number: {
      return Number();
    }
    case TokenType::Identifier: {
      return Identifier();
    }
    case TokenType::LParen: {
      return Paren();
    }
    case TokenType::LBrace: {
      return Record();
    }
    default:
      auto t = advance();
      throw std::runtime_error(FMT("Unexpected token " << t));
  }
}

// PostfixExpr = PrimaryExpr { FieldAccess | Call }
// FieldAccess = '.' Identifier
//        Call = '(' [ Expr { ',' Expr } ] ')'
std::unique_ptr<AstExpr> Parser::PostfixExpr() {
  auto result = PrimaryExpr();
  while (true) {
    switch (peek_type()) {
      case TokenType::Dot: {
        auto op = advance();
        auto id = Identifier();
        result = std::make_unique<AstFieldAccess>(op.loc, std::move(result),
                                                  id->name);
        break;
      }
      case TokenType::LParen: {
        auto op = advance();
        auto args = repsep(&Parser::Expr, TokenType::Comma, TokenType::RParen);

        consume(TokenType::RParen, "Expected ')' after call");

        result = std::make_unique<AstCall>(op.loc, std::move(result),
                                           std::move(args));
        break;
      }
      default:
        return result;
    }
  }
}

// UnaryExpr = Deref | Ref | Input | Alloc | Null | PostfixExpr
//     Deref = '*' UnaryExpr
//       Ref = '&' Identifier
//     Input = 'input'
//     Alloc = 'alloc' Expr
//      Null = 'null'
std::unique_ptr<AstExpr> Parser::UnaryExpr() {
  switch (peek_type()) {
    case TokenType::Star: {
      auto t = advance();
      return std::make_unique<AstDeref>(t.loc, UnaryExpr());
    }
    case TokenType::And: {
      auto t = advance();
      return std::make_unique<AstVarRef>(t.loc, Identifier());
    }
    case TokenType::Input: {
      auto t = advance();
      return std::make_unique<AstInput>(t.loc);
    }
    case TokenType::Alloc: {
      auto t = advance();
      return std::make_unique<AstAlloc>(t.loc, EqualityExpr());
    }
    case TokenType::Null: {
      auto t = advance();
      return std::make_unique<AstNull>(t.loc);
    }
    default:
      return PostfixExpr();
  }
}

// MultiplicativeExpr = UnaryExpr { ('*' | '/') UnaryExpr }
std::unique_ptr<AstExpr> Parser::MultiplicativeExpr() {
  return binary_op(&Parser::UnaryExpr, {TokenType::Star, TokenType::Slash});
}

// AdditiveExpr = MultiplicativeExpr { ('+' | '-') MultiplicativeExpr }
std::unique_ptr<AstExpr> Parser::AdditiveExpr() {
  return binary_op(&Parser::MultiplicativeExpr,
                   {TokenType::Plus, TokenType::Minus});
}

// RelationalExpr = AdditiveExpr { '>' AdditiveExpr }
std::unique_ptr<AstExpr> Parser::RelationalExpr() {
  return binary_op(&Parser::AdditiveExpr, {TokenType::Greater});
}

// RelationalExpr = RelationalExpr { '==' RelationalExpr }
std::unique_ptr<AstExpr> Parser::EqualityExpr() {
  return binary_op(&Parser::RelationalExpr, {TokenType::EqualEqual});
}

// ----------------------------------------------------------------------------
// STATEMENTS
// ----------------------------------------------------------------------------

// AssignmentStmt = Expr '=' Expr ';'
std::unique_ptr<AstStmtInNestedBlock> Parser::AssignmentStmt() {
  auto lhs = Expr();
  auto op = consume(TokenType::Equal, "expected '='");
  auto rhs = Expr();
  consume(TokenType::Semicolon, "expected ';' after assignment");
  return std::make_unique<AstAssignStmt>(op.loc, std::move(lhs),
                                         std::move(rhs));
}

// OutputStmt = 'output' Expr ';'
std::unique_ptr<AstStmtInNestedBlock> Parser::OutputStmt() {
  auto op = consume(TokenType::Output, "expected 'output'");
  auto expr = Expr();
  consume(TokenType::Semicolon, "expected ';' after output statement");
  return std::make_unique<AstOutputStmt>(op.loc, std::move(expr));
}

// WhileStmt = 'while' '(' Expr ')' Stmt
std::unique_ptr<AstStmtInNestedBlock> Parser::WhileStmt() {
  auto op = consume(TokenType::While, "expected 'while'");
  consume(TokenType::LParen, "expected '(' after while statement");
  auto cond = Expr();
  consume(TokenType::RParen, "expected ')' after expression");
  auto body = Stmt();
  return std::make_unique<AstWhileStmt>(op.loc, std::move(cond),
                                        std::move(body));
}

// IfStmt = 'if' '(' Expr ')' Stmt [ 'else' Stmt ]
std::unique_ptr<AstStmtInNestedBlock> Parser::IfStmt() {
  auto op = consume(TokenType::If, "expected 'if'");
  consume(TokenType::LParen, "expected '(' after if statement");
  auto cond = Expr();
  consume(TokenType::RParen, "expected ')' after expression");
  auto then = Stmt();
  if (peek_type() == TokenType::Else) {
    advance();
    auto els = Stmt();
    return std::make_unique<AstIfStmt>(op.loc, std::move(cond), std::move(then),
                                       std::move(els));
  }
  return std::make_unique<AstIfStmt>(op.loc, std::move(cond), std::move(then),
                                     nullptr);
}

// Stmt = OutputStmt | WhileStmt | IfStmt | '{' { Stmt } '}' | AssignmentStmt
std::unique_ptr<AstStmtInNestedBlock> Parser::Stmt() {
  switch (peek_type()) {
    case TokenType::Output: {
      return OutputStmt();
    }
    case TokenType::While: {
      return WhileStmt();
    }
    case TokenType::If: {
      return IfStmt();
    }
    case TokenType::LBrace: {
      // it could be a block or an assignment, cf. `{x:1}.x = 1`
      // which is btw incorrect (assignment to rvalue)
      // but that's job of the semantic analysis
      if (peek_type(2) == TokenType::Colon) {
        return AssignmentStmt();
      } else {
        auto op = advance();
        auto stmts = rep(&Parser::Stmt,
                         [this] { return peek_type() == TokenType::RBrace; });
        consume(TokenType::RBrace, "expected '}' after block");
        return std::make_unique<AstBlockStmt>(
            AstBlockStmt(op.loc, std::move(stmts)));
      }
    }
    default:
      return AssignmentStmt();
  }
}

// VarStmt = 'var' IdentifierDecl { ',' IdentifierDecl } ';'
std::unique_ptr<AstVarStmt> Parser::VarStmt() {
  auto op = consume(TokenType::Var, "expected 'var'");
  auto vars =
      repsep(&Parser::IdentifierDecl, TokenType::Comma, TokenType::Semicolon);
  if (vars.empty()) {
    error("expected variable declarations", peek());
  }
  consume(TokenType::Semicolon, "expected ';' after variable declaration");
  return std::make_unique<AstVarStmt>(op.loc, std::move(vars));
}

// ReturnStmt = 'return' Expr ';'
std::unique_ptr<AstReturnStmt> Parser::ReturnStmt() {
  auto op = consume(TokenType::Return, "expected 'return'");
  auto expr = Expr();
  consume(TokenType::Semicolon, "expected ';' after function return");
  return std::make_unique<AstReturnStmt>(op.loc, std::move(expr));
}

// FunBlockStmt = '{' { VarStmt } { Stmt } ReturnStmt '}'
std::unique_ptr<AstFunBlockStmt> Parser::FunBlockStmt() {
  auto op = consume(TokenType::LBrace, "expected '{' for function header");
  auto vars =
      rep(&Parser::VarStmt, [this] { return peek_type() != TokenType::Var; });
  auto stmts =
      rep(&Parser::Stmt, [this] { return peek_type() == TokenType::Return; });
  auto ret = ReturnStmt();
  consume(TokenType::RBrace, "expected '}' after function block");
  return std::make_unique<AstFunBlockStmt>(op.loc, std::move(vars),
                                           std::move(stmts), std::move(ret));
}

// IdentifierDecl = Identifier
std::unique_ptr<AstIdentifierDecl> Parser::IdentifierDecl() {
  auto id = Identifier();
  return std::make_unique<AstIdentifierDecl>(id->loc, id->name);
}

// FunDecl = Identifier '(' [ IdentifierDecl { ',' IdentifierDecl } ] ')'
// FunBlockStmt
std::unique_ptr<AstFunDecl> Parser::FunDecl() {
  auto id = Identifier();
  consume(TokenType::LParen, "expected '(' after function name");
  auto args =
      repsep(&Parser::IdentifierDecl, TokenType::Comma, TokenType::RParen);
  consume(TokenType::RParen, "expected ')' after function arguments");
  auto body = FunBlockStmt();
  return std::make_unique<AstFunDecl>(id->loc, id->name, std::move(args),
                                      std::move(body));
}

// Program = { FunDecl }
std::unique_ptr<AstProgram> Parser::Program() {
  auto funs = rep(&Parser::FunDecl, [this] { return at_the_end(); });
  return std::make_unique<AstProgram>(Loc{1, 1}, std::move(funs));
}

[[nodiscard]] bool Parser::at_the_end() const {
  return peek_type() == TokenType::Eof;
}

Token const& Parser::advance() {
  if (at_the_end()) {
    return tokens_.back();
  }
  assert(curr_ < tokens_.size() && "Parser::advance: out of tokens");
  return tokens_[curr_++];
}

TokenType const& Parser::peek_type(size_t nth) const {
  auto idx = curr_ + nth;
  if (idx >= tokens_.size()) {
    return tokens_.back().type;
  }
  return tokens_[idx].type;
}

Token const& Parser::peek() { return tokens_[curr_]; }

std::unique_ptr<AstExpr> Parser::binary_op(
    std::unique_ptr<AstExpr> (Parser::*operand)(),
    std::initializer_list<TokenType> types) {
  std::unique_ptr<AstExpr> result = (this->*operand)();

  while (types.end() != std::find(types.begin(), types.end(), peek_type())) {
    auto& token = advance();
    auto op = from_token_type(token.type);

    result = std::make_unique<AstBinaryOp>(token.loc, op, std::move(result),
                                           (this->*operand)());
  }

  return result;
}

template <typename T>
std::vector<std::unique_ptr<T>> Parser::rep(
    std::unique_ptr<T> (Parser::*elem)(), std::function<bool()> const& p_end) {
  std::vector<std::unique_ptr<T>> result;
  while (!p_end()) {
    result.push_back((this->*elem)());
  }
  return result;
}

template <typename T>
std::vector<T> Parser::repsep(T (Parser::*elem)(), TokenType sep,
                              TokenType end) {
  std::vector<T> result;

  if (peek_type() != end) {
    result.push_back((this->*elem)());
    while (peek_type() == sep) {
      advance();
      result.push_back((this->*elem)());
    }
  }

  return result;
}

Token const& Parser::consume(TokenType expected, std::string const& msg) {
  if (peek_type() == expected) {
    return advance();
  } else {
    error(msg, peek());
  }
}

std::unique_ptr<AstProgram> parse_program(std::string_view code) {
  return Parser(Lexer::Tokenize(code)).parse_program();
}
}  // namespace microc
