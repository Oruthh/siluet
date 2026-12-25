plugins {
    kotlin("jvm")
}

val jmhVersion = "1.37"

dependencies {
    implementation(project(":core"))
    implementation("org.openjdk.jmh:jmh-core:$jmhVersion")
    annotationProcessor("org.openjdk.jmh:jmh-generator-annprocess:$jmhVersion")
}

kotlin {
    jvmToolchain(21)
}

fun JavaExec.useBenchmarkClasspath() {
    group = "verification"
    classpath = sourceSets["main"].runtimeClasspath
    javaLauncher.set(project.the<JavaToolchainService>().launcherFor(project.java.toolchain))
}

tasks.register<JavaExec>("jmh") {
    description = "Runs the JMH benchmarks with the allocation profiler. Pass more JMH options with -PjmhArgs=\"...\"."
    useBenchmarkClasspath()
    mainClass.set("org.openjdk.jmh.Main")

    val results = layout.buildDirectory.file("results/jmh/results.json")
    doFirst { results.get().asFile.parentFile.mkdirs() }
    args("-prof", "gc", "-rf", "json", "-rff", results.get().asFile.absolutePath)
    args(providers.gradleProperty("jmhArgs").orNull?.split(" ").orEmpty())
}

tasks.register<JavaExec>("allocationProfile") {
    description = "Prints where a render allocates, sampled with JFR. Pass a workload name with --args=\"...\"."
    useBenchmarkClasspath()
    mainClass.set("dev.siluet.benchmark.AllocationProfileKt")
}
