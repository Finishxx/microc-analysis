package microc.benchmark

import microc.ExamplePrograms
import microc.parser.*
import microc.util.IOUtil.FilesOps
import org.openjdk.jmh.annotations.*
import org.openjdk.jmh.infra.Blackhole

import java.util.concurrent.TimeUnit
import scala.compiletime.uninitialized

@BenchmarkMode(Array(Mode.AverageTime))
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 30, time = 1, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 50, time = 1, timeUnit = TimeUnit.MILLISECONDS)
@Fork(2)
@State(Scope.Benchmark)
class ParserBenchmark extends ExamplePrograms {

  @Param(Array("peg", "ll"))
  var parserType: String = uninitialized

  def parser: Parser = Parser(parserType).get

  @Benchmark
  def parseExamples(bh: Blackhole): Unit = {
    ExamplePrograms.foreach { f =>
      bh.consume(parser.parseProgram(f.readAll()))
    }
  }
}
