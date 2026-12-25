# Benchmarks

JMH benchmarks of rendering cached templates. The module is not published.

```bash
./gradlew :benchmarks:jmh
./gradlew :benchmarks:jmh -PjmhArgs="-p workload=STOREFRONT,BANNER"
./gradlew :benchmarks:allocationProfile --args="STOREFRONT"
```

- `jmh` measures the time and the allocated bytes of one render. Compare `gc.alloc.rate.norm` (B/op) between versions:
  it hardly depends on the machine, while the time does. The results are also saved to `build/results/jmh/results.json`.
- `allocationProfile` samples a workload with JFR and prints which types and which Siluet code allocate. It is a ranking,
  not a measurement: shares differ by a few percentage points between runs.

The workloads are described in `Workload.kt`.
