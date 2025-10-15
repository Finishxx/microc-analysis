package microc

import java.io.File

trait ExamplePrograms:
  lazy val ExampleProgramsDir = new File("../tests/suites/run")
  lazy val ExamplePrograms: Array[File] =
    ExampleProgramsDir.listFiles(x => x.isFile && x.getName.endsWith(".uc"))
