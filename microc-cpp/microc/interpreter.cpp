#include "interpreter.h"

#include <ostream>

#include "ast.h"
#include "microc.h"

namespace microc {

i32 interpret(AstProgram const &program, std::vector<i32> const &args, IO &io) {
  // TODO: 3. impelement
  SUPPRESS_UNUSED(program);
  SUPPRESS_UNUSED(args);
  SUPPRESS_UNUSED(io);
  UNIMPLEMENTED();
}

void IO::write(i32 x) {
  if (ascii_) {
    sout_ << static_cast<char>(x);
  } else {
    sout_ << x;
    sout_ << "\n";
  }
}

i32 IO::read() {
  i32 in = -1;
  if (ascii_) {
    char c;
    while (sin_.get(c)) {
      if (c == '\n') continue;
      in = static_cast<unsigned char>(c);
      break;
    }
  } else {
    if (!(sin_ >> in)) {
      in = -1;
    }
  }
  return in;
}

void IO::flush() { sout_.flush(); }

}  // namespace microc
