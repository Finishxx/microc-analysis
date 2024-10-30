package microc.util

object CharacterSets {
  val NL: String = System.lineSeparator()

  def isNewLine(ch: Char): Boolean = ch == '\n' || ch == '\r'
}
