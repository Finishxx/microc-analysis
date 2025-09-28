package microc.util.json

/** JSON ADT */
enum JSON:
  case JSONObj(v: List[(JSONStr, JSON)])
  case JSONArr(v: List[JSON])
  case JSONStr(v: String)
  case JSONNum(v: Int)