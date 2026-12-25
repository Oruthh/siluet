package dev.siluet.benchmark;

import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Renders cached templates. Run with {@code -prof gc} and compare {@code gc.alloc.rate.norm} (bytes per render):
 * unlike the time, it hardly depends on the machine.
 *
 * <p>Written in Java because the JMH annotation processor does not read Kotlin sources.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class RenderBenchmark {
    @Param
    public Workload workload;

    private WorkloadRenderer renderer;

    @Setup
    public void setup() {
        renderer = workload.renderer();
    }

    @Benchmark
    public String render() {
        return renderer.render();
    }
}
