#pragma once

#include <cstddef>
#include <memory>
#include <ostream>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "lexer.h"
#include "microc.h"

using namespace std::literals;

namespace microc {

class AstNode;

template <typename T>
concept astnode = std::is_base_of_v<AstNode, T>;

template <microc::astnode T>
inline std::ostream &operator<<(std::ostream &os, std::unique_ptr<T> const &p) {
  return os << *p;
}

template <microc::astnode T>
inline std::ostream &operator<<(std::ostream &os, const T *p) {
  return os << *p;
}

enum class BinaryOperation { Plus, Minus, Times, Divide, Equal, GreaterThan };

inline std::string_view to_string(BinaryOperation op) {
  static const std::string_view names[] = {"+"sv, "-"sv,  "*"sv,
                                           "/"sv, "=="sv, ">"sv};
  return names[static_cast<size_t>(op)];
}

inline BinaryOperation from_token_type(TokenType type) {
  switch (type) {
    case TokenType::Plus:
      return BinaryOperation::Plus;
    case TokenType::Minus:
      return BinaryOperation::Minus;
    case TokenType::Star:
      return BinaryOperation::Times;
    case TokenType::Slash:
      return BinaryOperation::Divide;
    case TokenType::EqualEqual:
      return BinaryOperation::Equal;
    case TokenType::Greater:
      return BinaryOperation::GreaterThan;
    default:
      throw std::runtime_error("Invalid token type");
  }
}

class AstVisitor;

struct AstNode {
  Loc loc;

  explicit AstNode(Loc loc) : loc{loc} {}

  virtual ~AstNode() = default;

  virtual void accept(AstVisitor &v) = 0;

 private:
  friend std::ostream &operator<<(std::ostream &os, AstNode const &n);
};

struct AstStmt;
struct AstDecl;
struct AstIdentifierDecl;
struct AstFunDecl;

// ----------------------------------------------------------------------------
// EXPRESSIONS
// ----------------------------------------------------------------------------

struct AstExpr : public AstNode {
  explicit AstExpr(Loc loc) : AstNode(loc) {}
  ~AstExpr() override = default;

  void accept(AstVisitor &v) override;
};

struct AstNull : public AstExpr {
  explicit AstNull(Loc loc) : AstExpr(loc) {}

  void accept(AstVisitor &v) override;
};

struct AstNumber : public AstExpr {
  i32 value;

  AstNumber(Loc loc, i32 value) : AstExpr(loc), value{value} {}

  void accept(AstVisitor &v) override;
};

struct AstIdentifier : public AstExpr {
  std::string name;

  AstIdentifier(Loc loc, std::string name)
      : AstExpr(loc), name{std::move(name)} {}

  void accept(AstVisitor &v) override;

  bool operator==(AstIdentifier const &other) const {
    return name == other.name && loc == other.loc;
  }
};

struct AstBinaryOp : public AstExpr {
  BinaryOperation op;
  std::unique_ptr<AstExpr> left;
  std::unique_ptr<AstExpr> right;

  AstBinaryOp(Loc loc, BinaryOperation op, std::unique_ptr<AstExpr> left,
              std::unique_ptr<AstExpr> right)
      : AstExpr(loc), op{op}, left{std::move(left)}, right{std::move(right)} {}

  void accept(AstVisitor &v) override;
};

struct AstCall : public AstExpr {
  std::unique_ptr<AstExpr> target_fun;
  std::vector<std::unique_ptr<AstExpr>> args;

  AstCall(Loc loc, std::unique_ptr<AstExpr> target_fun,
          std::vector<std::unique_ptr<AstExpr>> &&args)
      : AstExpr(loc),
        target_fun{std::move(target_fun)},
        args{std::move(args)} {}

  void accept(AstVisitor &v) override;
};

struct AstInput : public AstExpr {
  explicit AstInput(Loc loc) : AstExpr(loc) {}

  void accept(AstVisitor &v) override;
};

struct AstAlloc : public AstExpr {
  std::unique_ptr<AstExpr> expr;

  explicit AstAlloc(Loc loc, std::unique_ptr<AstExpr> size)
      : AstExpr(loc), expr{std::move(size)} {}

  void accept(AstVisitor &v) override;
};

struct AstVarRef : public AstExpr {
  std::unique_ptr<AstIdentifier> id;

  AstVarRef(Loc loc, std::unique_ptr<AstIdentifier> id)
      : AstExpr(loc), id{std::move(id)} {}

  void accept(AstVisitor &v) override;
};

struct AstDeref : public AstExpr {
  std::unique_ptr<AstExpr> pointer;

  explicit AstDeref(Loc loc, std::unique_ptr<AstExpr> expr)
      : AstExpr(loc), pointer{std::move(expr)} {}

  void accept(AstVisitor &v) override;
};

using RecordField =
    std::pair<std::unique_ptr<AstIdentifier>, std::unique_ptr<AstExpr>>;

std::ostream &operator<<(std::ostream &os, RecordField const &f);

struct AstRecord : public AstExpr {
  std::vector<RecordField> fields;

  explicit AstRecord(Loc loc, std::vector<RecordField> &&fields)
      : AstExpr(loc), fields{std::move(fields)} {}

  void accept(AstVisitor &v) override;
};

struct AstFieldAccess : public AstExpr {
  std::unique_ptr<AstExpr> record;
  std::string field;

  AstFieldAccess(Loc loc, std::unique_ptr<AstExpr> record, std::string field)
      : AstExpr(loc), record{std::move(record)}, field{std::move(field)} {}

  void accept(AstVisitor &v) override;
};

// ----------------------------------------------------------------------------
// STATEMENTS
// ----------------------------------------------------------------------------

struct AstStmt : public AstNode {
  explicit AstStmt(Loc loc) : AstNode(loc) {}
  ~AstStmt() override = default;

  void accept(AstVisitor &v) override;
};

struct AstStmtInNestedBlock : public AstStmt {
  explicit AstStmtInNestedBlock(Loc loc) : AstStmt(loc) {}
  ~AstStmtInNestedBlock() override = default;

  void accept(AstVisitor &v) override;
};

struct AstAssignStmt : public AstStmtInNestedBlock {
  std::unique_ptr<AstExpr> lhs;
  std::unique_ptr<AstExpr> rhs;

  AstAssignStmt(Loc loc, std::unique_ptr<AstExpr> lhs,
                std::unique_ptr<AstExpr> rhs)
      : AstStmtInNestedBlock(loc), lhs{std::move(lhs)}, rhs{std::move(rhs)} {}

  void accept(AstVisitor &v) override;
};

struct AstBlockStmt : public AstStmtInNestedBlock {
  std::vector<std::unique_ptr<AstStmtInNestedBlock>> stmts;

  explicit AstBlockStmt(
      Loc loc, std::vector<std::unique_ptr<AstStmtInNestedBlock>> &&stmts)
      : AstStmtInNestedBlock(loc), stmts{std::move(stmts)} {}

  void accept(AstVisitor &v) override;
};

struct AstOutputStmt : public AstStmtInNestedBlock {
  std::unique_ptr<AstExpr> expr;

  explicit AstOutputStmt(Loc loc, std::unique_ptr<AstExpr> expr)
      : AstStmtInNestedBlock(loc), expr{std::move(expr)} {}

  void accept(AstVisitor &v) override;
};

struct AstWhileStmt : public AstStmtInNestedBlock {
  std::unique_ptr<AstExpr> cond;
  std::unique_ptr<AstStmt> body;

  AstWhileStmt(Loc loc, std::unique_ptr<AstExpr> cond,
               std::unique_ptr<AstStmt> body)
      : AstStmtInNestedBlock(loc),
        cond{std::move(cond)},
        body{std::move(body)} {}

  void accept(AstVisitor &v) override;
};

struct AstIfStmt : public AstStmtInNestedBlock {
  std::unique_ptr<AstExpr> cond;
  std::unique_ptr<AstStmtInNestedBlock> then_stmt;
  std::unique_ptr<AstStmtInNestedBlock> else_stmt;

  AstIfStmt(Loc loc, std::unique_ptr<AstExpr> cond,
            std::unique_ptr<AstStmtInNestedBlock> then_stmt,
            std::unique_ptr<AstStmtInNestedBlock> else_stmt)
      : AstStmtInNestedBlock(loc),
        cond{std::move(cond)},
        then_stmt{std::move(then_stmt)},
        else_stmt{std::move(else_stmt)} {}

  void accept(AstVisitor &v) override;
};

struct AstVarStmt : public AstStmt {
  std::vector<std::unique_ptr<AstIdentifierDecl>> decls;

  explicit AstVarStmt(Loc loc,
                      std::vector<std::unique_ptr<AstIdentifierDecl>> &&decls)
      : AstStmt(loc), decls{std::move(decls)} {}

  void accept(AstVisitor &v) override;
};

struct AstReturnStmt : public AstStmt {
  std::unique_ptr<AstExpr> expr;

  explicit AstReturnStmt(Loc loc, std::unique_ptr<AstExpr> expr)
      : AstStmt(loc), expr{std::move(expr)} {}

  void accept(AstVisitor &v) override;
};

struct AstFunBlockStmt : public AstStmt {
  std::vector<std::unique_ptr<AstVarStmt>> vars;
  std::vector<std::unique_ptr<AstStmtInNestedBlock>> stmts;
  std::unique_ptr<AstReturnStmt> ret;

  AstFunBlockStmt(Loc loc, std::vector<std::unique_ptr<AstVarStmt>> &&vars,
                  std::vector<std::unique_ptr<AstStmtInNestedBlock>> &&stmts,
                  std::unique_ptr<AstReturnStmt> ret)
      : AstStmt(loc),
        vars{std::move(vars)},
        stmts{std::move(stmts)},
        ret{std::move(ret)} {}

  void accept(AstVisitor &v) override;
};

// ----------------------------------------------------------------------------
// DECLARATIONS
// ----------------------------------------------------------------------------

struct AstDecl : public AstNode {
  explicit AstDecl(Loc loc) : AstNode(loc) {}
  ~AstDecl() override = default;

  void accept(AstVisitor &v) override;
};

struct AstIdentifierDecl : public AstDecl {
  std::string name;

  AstIdentifierDecl(Loc loc, std::string name)
      : AstDecl(loc), name{std::move(name)} {}

  void accept(AstVisitor &v) override;
};

struct AstFunDecl : public AstDecl {
  std::string name;
  std::vector<std::unique_ptr<AstIdentifierDecl>> params;
  std::unique_ptr<AstFunBlockStmt> body;

  AstFunDecl(Loc loc, std::string name,
             std::vector<std::unique_ptr<AstIdentifierDecl>> &&params,
             std::unique_ptr<AstFunBlockStmt> body)
      : AstDecl(loc),
        name{std::move(name)},
        params{std::move(params)},
        body{std::move(body)} {}

  void accept(AstVisitor &v) override;
};

struct AstProgram : public AstNode {
  std::vector<std::unique_ptr<AstFunDecl>> funs;

  explicit AstProgram(Loc loc, std::vector<std::unique_ptr<AstFunDecl>> &&funs)
      : AstNode{loc}, funs{std::move(funs)} {}

  [[nodiscard]] AstFunDecl *mainFun() const;
  void accept(AstVisitor &v) override;
};

class AstVisitor {
 public:
  virtual bool visit(AstNode &) { UNIMPLEMENTED(); }
  virtual bool visit(AstExpr &n) { return visit((AstNode &)n); }

  virtual bool visit(AstNull &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstNumber &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstIdentifier &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstBinaryOp &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstCall &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstInput &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstAlloc &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstVarRef &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstDeref &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstRecord &n) { return visit((AstExpr &)n); }
  virtual bool visit(AstFieldAccess &n) { return visit((AstExpr &)n); }

  virtual bool visit(AstStmt &n) { return visit((AstNode &)n); }
  virtual bool visit(AstStmtInNestedBlock &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstBlockStmt &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstAssignStmt &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstOutputStmt &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstWhileStmt &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstIfStmt &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstVarStmt &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstReturnStmt &n) { return visit((AstStmt &)n); }
  virtual bool visit(AstFunBlockStmt &n) { return visit((AstStmt &)n); }

  virtual bool visit(AstDecl &n) { return visit((AstNode &)n); }
  virtual bool visit(AstIdentifierDecl &n) { return visit((AstDecl &)n); }
  virtual bool visit(AstFunDecl &n) { return visit((AstDecl &)n); }
  virtual bool visit(AstProgram &n) { return visit((AstNode &)n); }

  template <astnode T>
  void visitChildren(std::vector<std::unique_ptr<T>> const &children) {
    for (auto const &child : children) {
      visitChild(child);
    }
  }

  template <astnode T>
  void visitChild(std::unique_ptr<T> const &child) {
    child->accept(*this);
  }

 protected:
  template <astnode T>
  void visitChild(T &n) {
    n.accept(*this);
  }
};

}  // namespace microc

template <>
struct std::hash<microc::Loc> {
  std::size_t operator()(microc::Loc const &s) const noexcept {
    std::size_t h1 = std::hash<size_t>{}(s.line());
    std::size_t h2 = std::hash<size_t>{}(s.col());
    return h1 ^ (h2 << 1);
  }
};

template <>
struct std::hash<microc::AstIdentifier> {
  std::size_t operator()(const microc::AstIdentifier &s) const noexcept {
    std::size_t h1 = std::hash<std::string>{}(s.name);
    std::size_t h2 = std::hash<microc::Loc>{}(s.loc);
    return h1 ^ (h2 << 1);
  }
};
