organization := "ni-apr"

name := "microc"

version := "0.1"

scalaVersion := "3.5.2"

scalacOptions ++= Seq("-unchecked", "-deprecation", "-feature")

libraryDependencies += "com.lihaoyi" %% "mainargs" % "0.7.7"
libraryDependencies += "org.scalameta" %% "munit" % "1.2.1" % Test
libraryDependencies += "org.typelevel" %% "cats-core" % "2.13.0"
libraryDependencies +=  "org.typelevel" %% "cats-collections-core" % "0.9.10"

libraryDependencies += "org.scalactic" %% "scalactic" % "3.2.19"
libraryDependencies += "org.scalatest" %% "scalatest" % "3.2.19" % "test"

testFrameworks += new TestFramework("munit.Framework")

// --------------------------------------------------------------------
// ASSEMBLY
// --------------------------------------------------------------------
assembly / assemblyJarName := "microc.jar"

// --------------------------------------------------------------------
// DOCKER
// --------------------------------------------------------------------
enablePlugins(DockerPlugin)
docker / dockerfile := {
  val artifact: File = assembly.value
  val artifactTargetPath = "/" + artifact.name

  new Dockerfile {
    from("eclipse-temurin:17-alpine")
    add(artifact, artifactTargetPath)
    entryPoint("java", "-jar", artifactTargetPath)
  }
}

// create both latest and current version
val imageOrgName = s"fikovnik"
docker / imageNames := Seq(
  ImageName(s"$imageOrgName/${name.value}:latest"),
  ImageName(s"$imageOrgName/${name.value}:${version.value}")
)

// --------------------------------------------------------------------
// JMH
// --------------------------------------------------------------------
enablePlugins(JmhPlugin)

// allow benchmarks in tests (cf. https://github.com/sbt/sbt-jmh)
import pl.project13.scala.sbt.JmhPlugin.JmhKeys.Jmh
Jmh / sourceDirectory := (Test / sourceDirectory).value
Jmh / classDirectory := (Test / classDirectory).value
Jmh / dependencyClasspath := (Test / dependencyClasspath).value
Jmh / compile := (Jmh / compile).dependsOn(Test / compile).value
Jmh / run := (Jmh / run).dependsOn(Jmh / Keys.compile).evaluated

// --------------------------------------------------------------------
// BUILD INFO
// --------------------------------------------------------------------
enablePlugins(BuildInfoPlugin)
buildInfoKeys := Seq[BuildInfoKey](
  name,
  version,
  BuildInfoKey.action("gitCommit") {
    val out = java.lang.Runtime
      .getRuntime
      .exec(Array("git", "rev-parse", "--short", "HEAD"))
      .inputReader()
      .readLine()
    if (out != null) out.strip() else "000000"
  }
)
