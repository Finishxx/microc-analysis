#pragma once

#include <cstdint>
#include <sstream>
#include <stdexcept>

using u8 = uint8_t;
using u16 = uint16_t;
using u32 = uint32_t;
using u64 = uint64_t;

using i8 = int8_t;
using i16 = int16_t;
using i32 = int32_t;
using i64 = int64_t;

#define FMT(...) \
  static_cast<std::stringstream &&>(std::stringstream() << __VA_ARGS__).str()

#define SUPPRESS_UNUSED(expr) \
  do {                        \
    (void)(expr);             \
  } while (0)

#define UNIMPLEMENTED()                          \
  do {                                           \
    stop("not implemented", __FILE__, __LINE__); \
  } while (0)

#define UNREACHABLE()                                \
  do {                                               \
    stop("reached unreachable", __FILE__, __LINE__); \
  } while (0)

[[noreturn]] inline void stop(const char *msg, const char *file, int line) {
  throw std::runtime_error(FMT(file << ":" << line << " : " << msg));
}

// for std::visit
// (courtesy of https://en.cppreference.com/w/cpp/utility/variant/visit)
template <class... Ts>
struct overload : Ts... {
  using Ts::operator()...;
};
// they say line not needed in C++20, but does not work without it
template <class... Ts>
overload(Ts...) -> overload<Ts...>;

namespace microc {
class Loc {
 public:
  Loc(size_t line, size_t col) : line_(line), col_(col) {}

  [[nodiscard]] size_t line() const { return line_; }
  [[nodiscard]] size_t col() const { return col_; }

  bool operator==(Loc const &other) const {
    return line_ == other.line_ && col_ == other.col_;
  }

  friend std::ostream &operator<<(std::ostream &os, Loc const &loc) {
    os << "[" << loc.line_ << ":" << loc.col_ << "]";
    return os;
  }

 private:
  size_t line_;
  size_t col_;
};

struct ProgramError : public std::runtime_error {
 public:
  std::string kind;
  std::string msg;
  Loc loc;

  ProgramError(std::string kind, std::string const &msg, Loc loc)
      : std::runtime_error{FMT(msg << " at " << loc)},
        kind{std::move(kind)},
        msg{msg},
        loc{loc} {}

 private:
  friend std::ostream &operator<<(std::ostream &os, ProgramError const &s) {
    os << s.what();
    return os;
  }
};
}  // namespace microc
// end
