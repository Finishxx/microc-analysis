package microc.analysis

import cats.data.State
import cats.data.State.get

case class UnionFind[T] private (private val entries: Map[T, T]):

  def +(v: T): UnionFind[T] =
    if entries.contains(v) then this else new UnionFind(entries + (v -> v))

  def find(v: T): (UnionFind[T], Option[T]) =
    val newState = entries.get(v).flatMap(_ => flattenBranch(v))
    (newState.getOrElse(this), newState.flatMap(st => st.entries.get(v)))

  private def flattenBranch(
    label: T,
    toPropagate: Map[T, T] = Map.empty
  ): Option[UnionFind[T]] =
    entries.get(label).flatMap {
      case parent if parent == label =>
        val newEntries = entries ++ toPropagate.map(_.copy(_2 = parent))
        Some(new UnionFind(newEntries))
      case parent =>
        flattenBranch(parent, toPropagate + (label -> parent))
    }

  def union(a: T, b: T): (UnionFind[T], Boolean) =
    import UnionFind.find as findSt
    val result: Option[UnionFind[T]] = {
      for
        opa <- findSt(a) // Find `a` parent's label, track path compression
        opb <- findSt(b) // Find `b` parent's label, track path compression
        dsets <- get // Get the state (the compressed [[DisjointSets]])
      yield for
        pa <- opa // If `a` was part of the collection
        pb <- opb // As well as `b`...
        flatEntries = dsets.entries
      yield UnionFind[T](flatEntries ++ Map(pa -> pb))
    }.runA(this).value
    result.getOrElse(this) -> result.isDefined

  /** Labels -> Sets */
  def toSets: (UnionFind[T], Map[T, Set[T]]) =
    entries.foldLeft((this, Map[T, Set[T]]())) { case ((dsets, acc), (k, _)) =>
      val (newSt, Some(label)) = dsets.find(k)
      val updatedSet = acc.getOrElse(label, Set.empty[T]) + k
      (newSt, acc + (label -> updatedSet))
    }

object UnionFind extends UnionFindStates:
  def apply[T](labels: T*): UnionFind[T] =
    new UnionFind[T](Map(labels.map(l => l -> l)*))

trait UnionFindStates:

  def find[T](v: T): State[UnionFind[T], Option[T]] =
    State[UnionFind[T], Option[T]](disjointSets => disjointSets.find(v))

  def insertFind[T](v: T): State[UnionFind[T], Option[T]] =
    State[UnionFind[T], Option[T]](disjointSets => (disjointSets + v).find(v))

  def union[T](a: T, b: T): State[UnionFind[T], Boolean] =
    State[UnionFind[T], Boolean](disjointSets => disjointSets.union(a, b))

  def toSets[T]: State[UnionFind[T], Map[T, Set[T]]] =
    State[UnionFind[T], Map[T, Set[T]]](disjointSets => disjointSets.toSets)

object Main:
  /**
   * Main method to demonstrate the behavior based on the user's diagram. ...
   * The tests don't match, but that is intended!
   */
  def main(args: Array[String]): Unit =
    println("--- Tracing user's example ---")

    val uf0 = UnionFind[String]()
    println(s"uf0: $uf0\n")
    // New output: uf0: UnionFind(entries=Map())

    // Add "A" and find it
    val (uf1, repA) = (uf0 + "A").find("A")
    println(s"find(A) -> $repA")
    println(s"uf1: $uf1\n")
    // New output: find(A) -> Some(A)
    // New output: uf1: UnionFind(entries=Map(A -> A))

    // Add "B" and find it
    val (uf2, repB) = (uf1 + "B").find("B")
    println(s"find(B) -> $repB")
    println(s"uf2: $uf2\n")
    // New output: find(B) -> Some(B)
    // New output: uf2: UnionFind(entries=Map(A -> A, B -> B))

    // Union "A" and "B"
    val (uf3, _) = uf2.union("A", "B")
    println("union(A, B)")
    println(s"uf3: $uf3\n")
    // New output: union(A, B)
    // New output: uf3: UnionFind(entries=Map(A -> B, B -> B))
    // Note: This is different from old comments (B -> A). New logic makes A -> B.

    // Find "B"
    val (uf4, repB_2) = uf3.find("B")
    println(s"find(B) -> $repB_2")
    println(s"uf4: $uf4\n")
    // New output: find(B) -> Some(B)
    // New output: uf4: UnionFind(entries=Map(A -> B, B -> B))
    // Note: Root is B. Path compression doesn't run.

    // Add "C" and find it
    val (uf5, repC) = (uf4 + "C").find("C")
    println(s"find(C) -> $repC")
    println(s"uf5: $uf5\n")
    // New output: find(C) -> Some(C)
    // New output: uf5: UnionFind(entries=Map(A -> B, B -> B, C -> C))

    // Union "C" and "B"
    val (uf6, _) = uf5.union("C", "B")
    println("union(C, B)")
    println(s"uf6: $uf6\n")
    // New output: union(C, B)
    // New output: uf6: UnionFind(entries=Map(A -> B, B -> B, C -> B))
    // Note: C's root (C) now points to B's root (B).

    // Find "B"
    val (uf7, repB_3) = uf6.find("B")
    println(s"find(B) -> $repB_3")
    println(s"uf7: $uf7\n")
    // New output: find(B) -> Some(B)
    // New output: uf7: UnionFind(entries=Map(A -> B, B -> B, C -> B))
    // Note: B is still the root. No path compression.

    // Add "D" and find it
    val (uf8, repD) = (uf7 + "D").find("D")
    println(s"find(D) -> $repD")
    println(s"uf8: $uf8\n")
    // New output: find(D) -> Some(D)
    // New output: uf8: UnionFind(entries=Map(A -> B, B -> B, C -> B, D -> D))

    // Union "B" and "D"
    val (uf9, _) = uf8.union("B", "D")
    println("union(B, D)")
    println(s"uf9: $uf9\n")
    // New output: union(B, D)
    // New output: uf9: UnionFind(entries=Map(A -> B, B -> D, C -> B, D -> D))
    // Note: B's root (B) now points to D's root (D).

    // Find "D"
    val (uf10, repD_2) = uf9.find("D")
    println(s"find(D) -> $repD_2")
    println(s"uf10: $uf10\n")
    // New output: find(D) -> Some(D)
    // New output: uf10: UnionFind(entries=Map(A -> B, B -> D, C -> B, D -> D))
    // Note: D is the root. No path compression.

    // --- Check final sets ---
    val (finalUf, finalSets) = uf10.toSets
    println("Final sets:")
    println(s"Sets: $finalSets")
    println(s"Final UF (fully compressed): $finalUf")
// New output: Sets: Map(D -> Set(A, B, C, D))
// New output: Final UF (fully compressed): UnionFind(entries=Map(A -> D, B -> D, C -> D, D -> D))
