#pragma once

#include <unordered_map>

#include "ast.h"

namespace microc {

struct SemanticError : ProgramError {
  bool operator==(SemanticError const& other) const {
    return msg == other.msg && loc == other.loc;
  }

  SemanticError(const std::string& msg, Loc loc)
      : ProgramError{"semantic error", msg, loc} {}
};

struct SemanticErrors : std::runtime_error {
  std::vector<SemanticError> errors;
  explicit SemanticErrors(std::vector<SemanticError> const& errors)
      : std::runtime_error{"Semantic errors"}, errors{errors} {}
};

using Declarations = std::unordered_map<AstIdentifier, AstDecl*>;

/** Semantic analysis for μC.
 *
 * It checks the following:
 *   - Use of an undeclared identifier.
 *   - Duplicate identifiers. note: there is a single namespace (shared by both
 * functions and identifiers)
 *   - Duplicate record field names.
 *   - Assignment to a function.
 *   - Getting address of a function.
 *
 * The result is a map of declarations, i.e., a map of identifiers to their
 * declarations.
 */
Declarations semantic_analysis(AstProgram& program);

}  // namespace microc
