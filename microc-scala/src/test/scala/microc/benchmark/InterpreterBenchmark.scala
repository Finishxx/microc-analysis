package microc.benchmark

import microc.Examples
import microc.analysis.SemanticAnalysis
import microc.ast.Program
import microc.interpreter.{Interpreter, InterpreterFactory}
import microc.parser._
import org.openjdk.jmh.annotations._
import org.openjdk.jmh.infra.Blackhole

import java.io.{StringReader, StringWriter}
import java.util.concurrent.TimeUnit

@BenchmarkMode(Array(Mode.AverageTime))
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 10, time = 1, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 10, time = 1, timeUnit = TimeUnit.MILLISECONDS)
@Fork(2)
@State(Scope.Benchmark)
class InterpreterBenchmark extends Examples {

  @Param(
    Array(
      "microc.interpreter.BasicInterpreter",
      "microc.interpreter.FunInterpreter"
    )
  )
  private var interpreterClassName: String = _

  private val Fib20 = new LLParser().parseProgram(ExampleFibRecursive)

  private def createInterpreter(p: Program): Interpreter = {
    val declarations = new SemanticAnalysis().analyze(p)
    val stdin = new StringReader("")
    val stdout = new StringWriter()
    val factory = InterpreterFactory.fromClassName(interpreterClassName)
    factory.create(p, declarations, stdin, stdout)
  }

  @Benchmark
  def fib25(bh: Blackhole): Unit = {
    val interpreter = createInterpreter(Fib20)
    bh.consume(interpreter.run(List(20)))
  }
}
