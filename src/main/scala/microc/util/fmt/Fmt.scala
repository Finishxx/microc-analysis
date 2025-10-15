package microc.util.fmt

import java.io.{StringWriter, Writer}
import scala.language.implicitConversions

/** Format type class */
trait Fmt[-A]:
  def apply(value: A): String =
    val sw = StringWriter()
    apply(value, sw)
    sw.toString

  def apply(value: A, writer: Writer): Unit

object Fmt:
  /** Allows for e.g. Fmt(5) */
  def apply[A](value: A)(using fmt: Fmt[A]): String = fmt(value)

/** Allows for e.g., 5.format */
extension [A](value: A)(using fmt: Fmt[A]) def format: String = Fmt(value)

// Example of providing an instance
//given fmtInt: Fmt[Int] with
//  def apply(value: Int, writer: Writer): Unit = writer.write(value.toString)
