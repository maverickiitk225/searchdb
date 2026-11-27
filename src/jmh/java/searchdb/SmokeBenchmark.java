package searchdb;

import org.openjdk.jmh.annotations.Benchmark;

public class SmokeBenchmark {
    @Benchmark
    public int noop() {
        return 0;
    }
}
