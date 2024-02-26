#include "ast.h"

#include <algorithm>
#include <memory>
#include <sstream>

namespace microc {

class AstPrinter : public AstVisitor {
 public:
  bool visit(AstNode &) override { return true; }

  bool visit(AstNull &n) override {
    os << "Null";
    os << n.loc;
    return true;
  }

  bool visit(AstNumber &n) override {
    os << "Number(" << n.value << ")";
    os << n.loc;
    return true;
  }

  bool visit(AstIdentifier &n) override {
    os << "Identifier(" << n.name << ")";
    os << n.loc;
    return true;
  }

  bool visit(AstBinaryOp &n) override {
    os << "BinaryOp(" << to_string(n.op) << ",";
    visitChild(*n.left);
    os << ",";
    visitChild(*n.right);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstCall &n) override {
    os << "CallFunExpr(";
    visitChild(*n.target_fun);
    os << ",";
    separted(n.args);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstInput &n) override {
    os << "Input";
    os << n.loc;
    return false;
  }

  bool visit(AstAlloc &n) override {
    os << "Alloc(";
    visitChild(*n.expr);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstVarRef &n) override {
    os << "VarRef(";
    visitChild(*n.id);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstDeref &n) override {
    os << "Deref(";
    visitChild(*n.pointer);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstRecord &n) override {
    os << "Record([";
    if (auto i = n.fields.begin(), e = n.fields.end(); i != e) {
      os << *i++;
      for (; i != e; ++i) {
        os << ", ";
        os << *i;
      }
    }
    os << "])";
    os << n.loc;
    return false;
  }

  bool visit(AstFieldAccess &n) override {
    os << "FieldAccess(";
    visitChild(*n.record);
    os << "," << n.field << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstBlockStmt &n) override {
    os << "BlockStmt(";
    separted(n.stmts);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstAssignStmt &n) override {
    os << "Assign(";
    visitChild(*n.lhs);
    os << ",";
    visitChild(*n.rhs);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstOutputStmt &n) override {
    os << "OutputStmt(";
    visitChild(*n.expr);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstWhileStmt &n) override {
    os << "WhileStmt(";
    visitChild(*n.cond);
    os << ",";
    visitChild(*n.body);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstIfStmt &n) override {
    os << "IfStmt(";
    visitChild(*n.cond);
    os << ",";
    visitChild(*n.then_stmt);
    os << ",";
    visitChild(*n.else_stmt);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstVarStmt &n) override {
    os << "VarStmt(";
    separted(n.decls);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstReturnStmt &n) override {
    os << "ReturnStmt(";
    visitChild(*n.expr);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstFunBlockStmt &n) override {
    os << "FunBlockStmt(";
    separted(n.vars);
    os << ",";
    separted(n.stmts);
    os << ",";
    visitChild(*n.ret);
    os << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstIdentifierDecl &n) override {
    os << "IdentifierDecl(" << n.name << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstFunDecl &n) override {
    os << "FunDecl(" << n.name << ",";
    separted(n.params);
    os << "," << n.body << ")";
    os << n.loc;
    return false;
  }

  bool visit(AstProgram &n) override {
    os << "Program(";
    separted(n.funs);
    os << ")";
    os << n.loc;
    return false;
  }

  std::string str() const { return os.str(); }

 private:
  std::stringstream os;

  template <astnode T>
  void separted(std::vector<std::unique_ptr<T>> &vec) {
    os << "[";
    if (auto i = vec.begin(), e = vec.end(); i != e) {
      visitChild(*i++);
      for (; i != e; ++i) {
        os << ", ";
        visitChild(*i);
      }
    }
    os << "]";
  }
};

std::ostream &operator<<(std::ostream &os, AstNode const &n) {
  AstPrinter printer;
  ((AstNode &)n).accept(printer);
  return os << printer.str();
}

std::ostream &operator<<(std::ostream &os, RecordField const &f) {
  auto const &[id, expr] = f;
  os << id << "," << expr;
  return os;
}

AstFunDecl *AstProgram::mainFun() const {
  auto it = std::find_if(funs.begin(), funs.end(),
                         [](auto const &f) { return f->name == "main"; });

  if (it != funs.end()) {
    return it->get();
  }

  return nullptr;
}

inline void AstNode::accept(AstVisitor &v) { v.visit(*this); }
inline void AstExpr::accept(AstVisitor &v) { v.visit(*this); }
inline void AstNull::accept(AstVisitor &v) { v.visit(*this); }
inline void AstIdentifier::accept(AstVisitor &v) { v.visit(*this); }
inline void AstNumber::accept(AstVisitor &v) { v.visit(*this); }
inline void AstBinaryOp::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(left);
    v.visitChild(right);
  }
}
inline void AstCall::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(target_fun);
    v.visitChildren(args);
  }
}
inline void AstInput::accept(AstVisitor &v) { v.visit(*this); }
inline void AstAlloc::accept(AstVisitor &v) { v.visit(*this); }
inline void AstVarRef::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(id);
  }
}
inline void AstDeref::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(pointer);
  }
}
inline void AstRecord::accept(AstVisitor &v) { v.visit(*this); }
inline void AstFieldAccess::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(record);
  }
}
inline void AstStmt::accept(AstVisitor &v) { v.visit(*this); }
inline void AstStmtInNestedBlock::accept(AstVisitor &v) { v.visit(*this); }
inline void AstBlockStmt::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChildren(stmts);
  }
}
inline void AstAssignStmt::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(lhs);
    v.visitChild(rhs);
  }
}
inline void AstOutputStmt::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(expr);
  }
}
inline void AstWhileStmt::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(cond);
    v.visitChild(body);
  }
}
inline void AstIfStmt::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(cond);
    v.visitChild(then_stmt);
    if (else_stmt) {
      v.visitChild(else_stmt);
    }
  }
}
inline void AstVarStmt::accept(AstVisitor &v) { v.visit(*this); }
inline void AstReturnStmt::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChild(expr);
  }
}
inline void AstFunBlockStmt::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChildren(vars);
    v.visitChildren(stmts);
    v.visitChild(ret);
  }
}
inline void AstDecl::accept(AstVisitor &v) { v.visit(*this); }
inline void AstIdentifierDecl::accept(AstVisitor &v) { v.visit(*this); }
inline void AstFunDecl::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChildren(params);
    v.visitChild(body);
  }
}
inline void AstProgram::accept(AstVisitor &v) {
  if (v.visit(*this)) {
    v.visitChildren(funs);
  }
}
}  // namespace microc
