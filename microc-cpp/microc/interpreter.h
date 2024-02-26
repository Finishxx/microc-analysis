#pragma once

#include <istream>
#include <ostream>
#include <string>
#include <vector>

#include "ast.h"

namespace microc {

class IO {
 public:
  IO(std::ostream& sout, std::istream& sin, bool ascii)
      : sout_{sout}, sin_{sin}, ascii_{ascii} {}

  void write(i32 x);
  i32 read();
  void flush();

 private:
  std::ostream& sout_;
  std::istream& sin_;
  bool ascii_;
};

struct InterpreterError : public ProgramError {
  InterpreterError(std::string const& msg, Loc loc)
      : ProgramError("execution error", msg, loc) {}
};

i32 interpret(AstProgram const& program, std::vector<i32> const& args, IO& io);

}  // namespace microc
