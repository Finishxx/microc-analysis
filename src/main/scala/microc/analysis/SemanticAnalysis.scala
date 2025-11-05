package microc.analysis

import cats.data.Validated.{Invalid, Valid}
import cats.data.{State, Validated}
import cats.kernel.Semigroup
import cats.syntax.all.*
import microc.ProgramException
import microc.ast.*
import microc.cli.Reporter
import microc.util.CharacterSets.NL

import scala.annotation.tailrec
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

  private val printer = AstPrinter(None)

  /**
   * Performs semantic analysis on the given program
   *
   * @param program
   *   the program to analyze
   * @return
   *   Mapping between identifies and their declarations throws
   *   `SemanticException` in the case the program violates any of the semantic
   *   checks.
   */
  def analyze(program: Program): Declarations =
    val bindings = program.funs.map(f => f.name -> f)
    val duplicates = bindings
      .groupBy(_._1)
      .collect {
        case (x, ys) if ys.size > 1 => ys.map(_._2)
      }
      .toList

    if duplicates.isEmpty then
      analyzeNode(program)
        .runA(bindings.toMap)
        .value
        .valueOr(e => throw SemanticException(e))
    else
      throw SemanticException(
        for
          duplicate <- duplicates
          (firstOccurrence, otherOccurrences) = (duplicate.head, duplicate.tail)
          otherOccurrence <- otherOccurrences
        yield err.alreadyDefinedError(
          firstOccurrence.name,
          firstOccurrence.loc,
          otherOccurrence.loc
        )
      )

    // program.funs.traverse(f => checkDuplicates(f.name, f, f.loc)).map(_.combineAll)

  private def analyzeProgram(
    program: Program
  ): State[Env, Validated[List[SemanticError], Declarations]] =
    // Add all to Env
    ???

  /**
   * Building up the environment and collecting results along the way.
   *
   * Other way would be to first try to collect any SemanticErrors and then do
   * another pass and collect Declarations. This would split the logic for
   * propagating environment and checking semantics from building the
   * Declarations
   */
  private def analyzeNode(
    node: AstNode
  ): State[Env, Validated[List[SemanticError], Declarations]] =
    node match
      case Program(funs, loc) =>
        funs.traverse(analyzeNode).map(_.combineAll)

      case RecordField(name, expr, loc) => analyzeNode(expr)

      case decl: Decl =>
        decl match

          case IdentifierDecl(name, loc) =>
            for
              dup <- checkDuplicates(name, decl, loc)
              _ <- addDeclToEnv(name, decl)
            yield dup

          case FunDecl(name, params, block, loc) =>
            for
              // Decided to load all functions first instead
              // dup <- checkDuplicates(name, decl, loc)
              // _ <- addDeclToEnv(name, decl)
              oldState <- State.get[Env]
              p <- params.traverse(analyzeNode).map(_.combineAll)
              b <- analyzeNode(block)
              _ <- State.set(oldState)
            yield p |+| b // |+| dup
      // end Decl

      case expr: Expr =>
        expr match
          case Null(loc)           => State.pure(ok)
          case Number(value, loc)  => State.pure(ok)
          case Input(loc)          => State.pure(ok)
          case Alloc(expr, loc)    => analyzeNode(expr)
          case Deref(pointer, loc) =>
            /*pointer match
               case Identifier(name, loc) =>
                for
                  state <- State.get[Env]
                  errs <- State.pure(state.get(name) match
                    case Some(value) =>
                      value match
                        case FunDecl(name, params, block, loc) =>
                          ???
                        case _ => ok
                    case None => ok
                  )
                  s <- analyzeNode(pointer)
                yield errs |+| s*/
            analyzeNode(pointer)

          case FieldAccess(record, field, loc) => analyzeNode(record)

          case id @ Identifier(name, loc) =>
            State.inspect(env =>
              val decl = env.get(name)
              decl match
                case Some(d) => ok(Map(id -> d))
                case None    => err.undeclaredIdentifier(name, expr.loc)
            )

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

          case VarRef(id, loc) =>
            for
              identifier <- analyzeNode(id)
              env <- State.get
            yield identifier |+|
              (env.get(id.name) match
                case Some(_: FunDecl) => err.functionDeref(loc)
                case Some(_)          => ok
                case None => err.undeclaredIdentifier(id.name, expr.loc)
              )

          case Record(fields, loc) =>
            // "duplicate field name 'a'"
            // x = {a: 1, b: 2, a: 1};
            val duplicates = fields
              .groupBy(_.name)
              .collect {
                case (str, occurrences) if occurrences.size > 1 => occurrences
              }
              .toList
            val dupRes =
              if duplicates.isEmpty then ok
              else err.duplicateFields(duplicates.map(_(1)))

            // "nested record are not allowed"
            // x = {a: {b: 1}};
            val nested: List[RecordField] =
              fields.filter(_.expr.isInstanceOf[Record])
            val nestedRes =
              if nested.size.isEmpty then ok else err.nestedRecords(nested)

            for
              dup <- State.pure(dupRes)
              nest <- State.pure(nestedRes)
              // Analyze expressions in fields
              children <- fields
                .map(_.expr)
                .traverse(analyzeNode(_))
                .map(_.combineAll)
            yield dup |+| nest |+| children
      // end Expr

      case stmt: Stmt =>
        stmt match
          case ReturnStmt(expr, loc) => analyzeNode(expr)

          case VarStmt(decls, loc) =>
            decls.traverse(analyzeNode).map(_.combineAll)

          case nestedStmt: StmtInNestedBlock =>
            nestedStmt match
              case OutputStmt(expr, loc) => analyzeNode(expr)

              case NestedBlockStmt(body, loc) =>
                body.traverse(analyzeNode(_)).map(_.combineAll)

              case WhileStmt(guard, block, loc) =>
                for
                  g <- analyzeNode(guard)
                  b <- analyzeNode(block)
                yield g |+| b

              case IfStmt(guard, thenBranch, elseBranch, loc) =>
                for
                  g <- analyzeNode(guard)
                  t <- analyzeNode(thenBranch)
                  e <- elseBranch.map(analyzeNode(_)).getOrElse(State.pure(ok))
                yield g |+| t |+| e

              case AssignStmt(left, right, loc) =>
                for
                  env <- State.get[Env]
                  // "cannot assign into rvalue {x:1}.x[3:9]"
                  // {x:1}.x = 3;
                  // "cannot assign into rvalue 3[3:4]
                  // 3 = 3;
                  rvalueRes =
                    if left.isRvalue then err.rvalueAssign(left, loc) else ok
                  // "cannot assign to a function"
                  // f = x;
                  funRes = left match
                    case Identifier(name, _) =>
                      env.get(name) match
                        case Some(FunDecl(_, _, _, _)) =>
                          err.cannotAssignToAFunction(loc)
                        case _ => ok
                    case _ => ok

                  l <- analyzeNode(left)
                  r <- analyzeNode(right)
                yield rvalueRes |+| funRes |+| l |+| r

          case block: Block =>
            block match
              case NestedBlockStmt(body, loc) =>
                body.traverse(analyzeNode).map(_.combineAll)

              case FunBlockStmt(vars, stmts, ret, loc) =>
                for
                  v <- vars.traverse(analyzeNode).map(_.combineAll)
                  s <- stmts.traverse(analyzeNode).map(_.combineAll)
                  r <- analyzeNode(ret)
                yield v |+| s |+| r
      // end Stmt
  end analyzeNode

  /** Returns true if expression is an rvalue e.g. {x:1}.x or 3 */
  extension (expr: Expr)
    @tailrec
    private def isRvalue: Boolean =
      expr match
        case _: Null | _: Number | _: VarRef | _: BinaryOp | _: Input |
            _: Record =>
          true
        case _: CallFuncExpr => true // I think that is the case
        case _: Identifier | _: Alloc | _: Deref => false
        case FieldAccess(record, _, _)           => record.isRvalue

  /** Checks for duplicates */
  private def checkDuplicates(
    name: String,
    decl: Decl,
    loc: Loc
  ): State[Env, Validated[List[SemanticError], Declarations]] =
    for dup <- State.inspect((env: Env) =>
        env.get(name) match
          case Some(dup) => err.alreadyDefined(name, dup.loc, loc)
          case None      => ok
      )
    yield dup

  /** Add declaration with given name to environment, don't check duplicates */
  private def addDeclToEnv(
    name: String,
    decl: Decl
  ): State[Env, Validated[List[SemanticError], Declarations]] =
    State.modify[Env](env => env + (name -> decl)).as(ok)

  // Helpers for succinct error reporting

  private def ok: Valid[Declarations] =
    Valid(Map.empty)

  private def ok(declarations: Declarations): Valid[Declarations] =
    Valid(declarations)

  private def decl(identifier: Identifier, decl: Decl): Valid[Declarations] =
    Valid(Map(identifier -> decl))

  private def err: Err.type = Err
  private object Err:

    type ErrType = Invalid[List[SemanticError]]

    def invalid(msg: String, loc: Loc): Invalid[List[SemanticError]] =
      Invalid(List(SemanticError(msg, loc)))

    def alreadyDefined(
      name: String,
      originalLoc: Loc,
      duplicateLoc: Loc
    ): ErrType =
      Invalid(List(alreadyDefinedError(name, originalLoc, duplicateLoc)))

    def alreadyDefinedError(
      name: String,
      originalLoc: Loc,
      duplicateLoc: Loc
    ): SemanticError =
      SemanticError(
        s"identifier '$name' already declared ([$originalLoc])",
        duplicateLoc
      )

    def undeclaredIdentifier(name: String, loc: Loc): ErrType =
      invalid(s"identifier '$name' not declared", loc)

    def duplicateFields(duplicates: List[RecordField]): ErrType =
      Invalid(
        for duplicate <- duplicates
        yield SemanticError(
          s"duplicate field name '${duplicate.name}'",
          duplicate.loc
        )
      )

    def nestedRecords(nested: List[RecordField]): ErrType =
      Invalid(
        for nest <- nested
        yield SemanticError(
          "nested record are not allowed",
          nest.loc
        )
      )

    def functionDeref(loc: Loc): ErrType =
      invalid("cannot take an address of a function", loc)

    def cannotAssignToAFunction(location: Loc): ErrType =
      invalid("cannot assign to a function", location)

    def rvalueAssign(left: Expr, loc: Loc): ErrType =
      invalid(
        s"cannot assign into rvalue ${printer.print(left)}[${left.loc}]",
        loc
      )
  end Err
// Just cats things

implicit val declSemigroup: Semigroup[Decl] = (x: Decl, y: Decl) =>
  if x != y then
    // Should never happen
    throw Exception("One location in source code points to two declarations")
  else x
// define how to combine two Decl instances
// e.g., choose one, merge fields, or raise error for duplicates
// If merging doesn't make sense, pick one or throw an error
