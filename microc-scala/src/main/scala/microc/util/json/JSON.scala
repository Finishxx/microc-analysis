package microc.util.json

/** JSON ADT */
enum JSON2:
  case JSONObj(v: List[(JSON2.JSONStr, JSON2)])
  case JSONArr(v: List[JSON2])
  case JSONStr(v: String)
  case JSONNum(v: Int)

sealed trait JSON
case class JSONObj(v: List[(JSONStr, JSON)]) extends JSON
case class JSONArr(v: List[JSON]) extends JSON
case class JSONStr(v: String) extends JSON
case class JSONNum(v: Int) extends JSON
