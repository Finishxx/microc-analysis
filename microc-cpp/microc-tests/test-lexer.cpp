#include <algorithm>
#include <numeric>
#include <sstream>
#include <string_view>
#include <vector>

#include "lexer.h"
#include "tests.h"

namespace microc {

#define LEXER_TEST(name, code)                                               \
  TEST(Lexer, name) {                                                        \
    auto tokens = Lexer::Tokenize(code);                                     \
    if (auto it =                                                            \
            std::find_if(tokens.begin(), tokens.end(),                       \
                         [](auto t) { return t.type == TokenType::Error; }); \
        it != std::end(tokens)) {                                            \
      FAIL() << "Error token found at" << it->loc;                           \
    }                                                                        \
    ApprovalTests::Approvals::verify(tokens);                                \
  }

LEXER_TEST(Number, "1234")

LEXER_TEST(Identifier, "main")

LEXER_TEST(Condition, "if (x == y) { x = 0 } else { x = 1 }");

LEXER_TEST(Function,
           "int main(x) {\n"
           " var y,z;\n"
           " z = alloc input;\n"
           " y = &x;\n"
           " while(x > 0) {\n"
           "    *y = *y - *z;\n"
           "    output x;\n"
           "  }\n"
           "  z = null;\n"
           "  return x;\n"
           "}")

}  // namespace microc