#pragma once

#include <cassert>
#include <ostream>
#include <string>
#include <string_view>
#include <vector>

#include "microc.h"

namespace microc {

struct ParseError : public ProgramError {
  ParseError(std::string const &msg, Loc loc)
      : ProgramError{"parse error", msg, loc} {}
};

// clang-format off
#define TOKENS \
  V(LParen) \
  V(RParen) \
  V(LBrace) \
  V(RBrace) \
  V(Colon) \
  V(Semicolon) \
  V(Comma) \
  V(Dot) \
  V(Minus) \
  V(Plus) \
  V(Star) \
  V(Slash) \
  V(Greater) \
  V(And) \
  V(Equal) \
  V(EqualEqual) \
  V(Identifier)\
  V(Number)\
  V(If) \
  V(Else) \
  V(Null) \
  V(Var) \
  V(Return) \
  V(While) \
  V(Alloc) \
  V(Input) \
  V(Output) \
  V(Error) \
  V(Eof)
// clang-format on

enum class TokenType {
#define V(X) X,
  TOKENS
#undef V
};

inline std::ostream &operator<<(std::ostream &os, TokenType const &tt) {
  switch (tt) {
#define V(X)         \
  case TokenType::X: \
    os << #X;        \
    break;

    TOKENS

#undef V

    default:
      assert(false);
  }

  return os;
}

struct Token {
  TokenType type;
  std::string_view val;
  Loc loc;

  friend std::ostream &operator<<(std::ostream &os, Token const &token) {
    os << token.type << "(" << token.val << ")" << token.loc;
    return os;
  }
};

class Lexer {
 public:
  static std::vector<Token> Tokenize(const std::string_view input) {
    std::vector<Token> tokens;
    auto lexer = Lexer(input);

    while (true) {
      auto token = lexer.next();
      tokens.push_back(token);
      if (token.type == TokenType::Eof) {
        break;
      }
    }

    return tokens;
  }

  explicit Lexer(std::string_view input)
      : curr_{input.data()},
        end_{input.data() + input.length()},
        line_{1},
        col_{0} {}

  Token next() {
    while (!eof()) {
      char c = advance();

      if (isspace(c)) {
        continue;
      }

      switch (c) {
        case '/':
          if (advance_if('/')) {
            single_comment();
          } else if (advance_if('*')) {
            multiline_comment();
          } else {
            return create_token(TokenType::Slash);
          }
          break;
        case '(':
          return create_token(TokenType::LParen);
        case ')':
          return create_token(TokenType::RParen);
        case '{':
          return create_token(TokenType::LBrace);
        case '}':
          return create_token(TokenType::RBrace);
        case ':':
          return create_token(TokenType::Colon);
        case ';':
          return create_token(TokenType::Semicolon);
        case ',':
          return create_token(TokenType::Comma);
        case '.':
          return create_token(TokenType::Dot);
        case '-':
          return create_token(TokenType::Minus);
        case '+':
          return create_token(TokenType::Plus);
        case '*':
          return create_token(TokenType::Star);
        case '>':
          return create_token(TokenType::Greater);
        case '&':
          return create_token(TokenType::And);
        case '=': {
          auto loc = current_loc();
          if (advance_if('=')) {
            return create_token(TokenType::EqualEqual, curr_, loc);
          } else {
            return create_token(TokenType::Equal, curr_, loc);
          }
        }
        default:
          if (isdigit(c)) {
            return number();
          } else if (is_identifier_start(c)) {
            return identifier_or_keyword();
          } else {
            return create_token(TokenType::Error);
          }
      }
    }

    return create_token(TokenType::Eof);
  }

 private:
  void single_comment() {
    while (!eof()) {
      char c = advance();
      if (c == '\n' || c == '\r') {
        break;
      }
    }
  }

  void multiline_comment() {
    while (true) {
      if (eof()) {
        throw ParseError("Unexpected end of multiline comment", current_loc());
      }
      char c = advance();
      if (c == '*' && advance_if('/')) {
        break;
      }
    }
  }

  Token number() {
    auto loc = current_loc();
    auto start = curr_ - 1;

    while (!eof() && isdigit(peek())) {
      advance();
    }

    return create_token(TokenType::Number, start, loc);
  }

  Token identifier_or_keyword() {
    auto loc = current_loc();
    auto start = curr_ - 1;

    while (!eof() && is_identifier_part(peek())) {
      advance();
    }

    auto identifier = std::string_view(start, curr_ - start);
    using namespace std::literals;


    if (identifier == "if"sv) {
      return create_token(TokenType::If);
    } else if (identifier == "else"sv) {
      return create_token(TokenType::Else);
    } else if (identifier == "null"sv) {
      return create_token(TokenType::Null);
    } else if (identifier == "var"sv) {
      return create_token(TokenType::Var);
    } else if (identifier == "return"sv) {
      return create_token(TokenType::Return);
    } else if (identifier == "while"sv) {
      return create_token(TokenType::While);
    } else if (identifier == "alloc"sv) {
      return create_token(TokenType::Alloc);
    } else if (identifier == "input"sv) {
      return create_token(TokenType::Input);
    } else if (identifier == "output"sv) {
      return create_token(TokenType::Output);
    }

    return create_token(TokenType::Identifier, start, loc);
  }

  static bool is_identifier_start(char c) { return isalpha(c) || c == '_'; }

  static bool is_identifier_part(char c) { return isalnum(c) || c == '_'; }

  [[nodiscard]] Token create_token(TokenType type) const {
    return create_token(type, curr_, current_loc());
  }

  Token create_token(TokenType type, const char *start, const Loc loc) const {
    return {type, std::string_view(start, curr_ - start), loc};
  }

  [[nodiscard]] bool eof() const { return curr_ == end_; }

  char advance() {
    assert(!eof());

    char c = *curr_++;

    if (c == '\n') {
      ++line_;
      col_ = 0;
    } else {
      ++col_;
    }

    return c;
  }

  bool advance_if(const char c) {
    if (eof() || c != peek()) {
      return false;
    }
    advance();
    return true;
  }

  [[nodiscard]] char peek() const {
    assert(!eof());
    return *curr_;
  }

  [[nodiscard]] Loc current_loc() const { return {line_, col_}; }

  const char *curr_;
  const char *end_;
  size_t line_;
  size_t col_;
};

}  // namespace microc
