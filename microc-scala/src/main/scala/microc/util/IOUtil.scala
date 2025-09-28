package microc.util

import java.io.{File, InputStream}
import scala.util.Using

object IOUtil:
  extension (file: File)
    def readAll(): String = java.nio.file.Files.readString(file.toPath)

  extension (stream: InputStream)
    def readAll(): String =
      Using(stream)(stream => new String(stream.readAllBytes(), "UTF-8")).get
