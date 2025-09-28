package microc.analysis

import microc.ProgramException
import microc.ast.{Decl, Loc, Program}
import microc.cli.Reporter
import microc.util.CharacterSets.NL

import scala.collection.immutable.Map

case class SemanticError(msg: String, loc: Loc)

case class SemanticException(errors: List[SemanticError])
    extends ProgramException("Semantic errors: " + errors.mkString("\n")):

  override def format(reporter: Reporter): String =
    errors
      .sortBy(_.loc)
      .map(x => reporter.formatError("semantic", x.msg, x.loc))
      .mkString(NL)

/**
 * Semantic analysis for μC.
 *
 * It checks the following:
 *   - Use of undeclared identifiers.
 *   - Duplicate identifiers. note: there is a single namespace (shared by both
 *     functions and identifiers)
 *   - Duplicate record field names.
 *   - Assignment to a function.
 *   - Getting address of a function.
 *
 * The result is a map of declarations, i.e., a map of identifiers to their
 * declarations.
 */
class SemanticAnalysis:
  type Env = Map[String, Decl]

  /**
   * Performs semantic analysis on the given program
   * @param program
   *   the program to analyze
   * @return
   *   Mapping between identifies and their declarations throws
   *   `SemanticException` in the case the program violates any of the semantic
   *   checks.
   */
  def analyze(program: Program): Declarations =
    ??? // TODO 1: implement the analysis (cf. class doc)
