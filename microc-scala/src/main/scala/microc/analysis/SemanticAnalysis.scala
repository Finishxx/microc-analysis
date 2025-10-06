package microc.analysis

import cats.data.Validated.{Invalid, Valid}
import cats.data.{State, Validated}
import cats.kernel.Semigroup
import cats.syntax.all.*
import microc.ProgramException
import microc.ast.*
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
 *     - On identifier use, looks for the identifier in current environment
 *   - Duplicate identifiers. note: there is a single namespace (shared by both
 *     functions and identifiers)
 *     - On encountering a declarations checks the environment for duplicates
 *   - Duplicate record field names.
 *     - Inside record node checks for duplicates
 *   - Assignment to a function.
 *     - On encountering assignment checks that the Decl is not a FunDecl
 *   - Getting address of a function.
 *     - Is forbidden
 *   - Cannot assign to a rvalue
 *     - Check during assignments
 *   - Cannot add new fields to existing records
 *     - Records fields need to be in the environment or something???
 *   - Nested records are not allowed
 *     - Check on record definition???
 *
 * The result is a map of declarations, i.e., a map of identifiers to their
 * declarations.
 */
class SemanticAnalysis:
  /** Local environment being analyzed */
  type Env = Map[String, Decl]
  object Env:
    def empty: Env = Map.empty

  type SemanticState[A] = State[Env, Validated[List[SemanticError], A]]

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
    analyzeNode(program)
      .runA(Env.empty)
      .value
      .valueOr(e => throw SemanticException(e))

  /**
   * Building up the environment and collecting results along the way.
   *
   * Warning: At the moment the environment is only propagating down, which is
   * wrong.
   *
   * Other way would be to first try to collect any SemanticErrors and then do
   * another pass and collect Declarations. This would split the logic for
   * propagating environment and checking semantics from building the
   * Declarations
   */
  def analyzeNode(
    node: AstNode
  ): State[Env, Validated[List[SemanticError], Declarations]] =
    node match
      case expr: Expr =>
        expr match
          case Null(loc)          => State.pure(ok)
          case Number(value, loc) => State.pure(ok)
          case Identifier(name, loc) =>
            for env <- State.get
            yield
              if env.contains(name) then ok
              else undeclaredIdentifier(name, expr.loc)

          case BinaryOp(operator, left, right, loc) =>
            for
              left <- analyzeNode(left)
              right <- analyzeNode(right)
            yield left |+| right

          case CallFuncExpr(targetFun, args, loc) =>
            for
              targetRes <- analyzeNode(targetFun)
              argRes <- args.traverse(arg => analyzeNode(arg)).map(_.combineAll)
            yield targetRes |+| argRes

          case Input(loc)       => State.pure(ok)
          case Alloc(expr, loc) => analyzeNode(expr)
          case VarRef(id, loc) =>
            for env <- State.get
            yield
              if env.contains(id.name) then ok
              else undeclaredIdentifier(id.name, expr.loc)

          case Deref(pointer, loc) => analyzeNode(pointer)
          case Record(fields, loc) =>
            // x = {a: 1, b: 2, a: 1};
            // "duplicate field name 'a'"
            val duplicates = fields
              .groupBy(_.name)
              .collect {
                case (str, occurrences) if occurrences.size > 1 => occurrences
              }
              .toList
            val dupRes = if duplicates.size < 1 then ok
            duplicateFields(duplicates.map(_.head))

            // x = {a: {b: 1}};
            // "nested record are not allowed"

            ???
          case FieldAccess(record, field, loc) =>
            ???
      case stmt: Stmt =>
        stmt match
          case block: StmtInNestedBlock =>
            block match
              case AssignStmt(left, right, loc) =>
                // {x:1}.x = 3;
                // 3 = 3;
                // f = x;
                ???
              case NestedBlockStmt(body, loc)                 => ???
              case IfStmt(guard, thenBranch, elseBranch, loc) => ???
              case WhileStmt(guard, block, loc)               => ???
              case OutputStmt(expr, loc)                      => ???
          case block: Block          => ???
          case ReturnStmt(expr, loc) => ???
          case VarStmt(decls, loc)   => ???
      case decl: Decl =>
        decl match
          case IdentifierDecl(name, loc)         => ???
          case FunDecl(name, params, block, loc) => ???
      case RecordField(name, expr, loc) => ???
      case Program(funs, loc)           => ???

  // Helpers for succinct error reporting

  private def ok: Valid[Declarations] =
    Valid(Map.empty)

  private def decl(identifier: Identifier, decl: Decl): Valid[Declarations] =
    Valid(Map(identifier -> decl))

  private def undeclaredIdentifier(
    name: String,
    loc: Loc
  ): Invalid[List[SemanticError]] =
    Invalid(
      List(
        SemanticError(
          s"identifier '$name' not declared",
          loc
        )
      )
    )
  private def duplicateFields(
    duplicates: List[RecordField]
  ): Invalid[List[SemanticError]] =
    Invalid(
      for duplicate <- duplicates
      yield SemanticError(
        s"duplicate occurence of '${duplicate.name}'",
        duplicate.loc
      )
    )

// Just cats things

implicit val declSemigroup: Semigroup[Decl] = (x: Decl, y: Decl) =>
  if x != y then
    // Should never happen
    throw Exception("One location in source code points to two declarations")
  else x
// define how to combine two Decl instances
// e.g., choose one, merge fields, or raise error for duplicates
// If merging doesn't make sense, pick one or throw an error
