package microc

import microc.analysis.Declarations

package object ast:

  /** Defines convenient operation on identifiers */
  extension (that: Identifier)
    /**
     * Links an identifier to its declaration.
     *
     * @param declarations
     *   a set of declaration to use for the lookup
     * @return
     *   identifier's declaration
     */
    def declaration(implicit declarations: Declarations): Decl = declarations(
      that
    )

  extension (that: Expr)
    def declarations(implicit declarations: Declarations): Set[Decl] =
      that.tree.collect { case x: Identifier =>
        x.declaration
      }.toSet
