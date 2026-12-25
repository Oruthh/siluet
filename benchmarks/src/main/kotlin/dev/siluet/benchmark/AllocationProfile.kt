package dev.siluet.benchmark

import jdk.jfr.Recording
import jdk.jfr.consumer.RecordedEvent
import jdk.jfr.consumer.RecordingFile
import java.nio.file.Files
import kotlin.random.Random

private const val WARMUP_RENDERS = 50_000
private const val RECORDED_RENDERS = 300_000
private const val PRINTED_ROWS = 15
private const val MAX_PADDING = 8_192

@Volatile
private var padding: ByteArray? = null

/** Prints the types and the Siluet code that allocate during a render, as a share of all allocated bytes. */
fun main(args: Array<String>) {
    val workload = Workload.valueOf(args.firstOrNull() ?: Workload.STOREFRONT.name)
    val renderer = workload.renderer()
    var outputLength = 0L

    repeat(WARMUP_RENDERS) { outputLength += renderer.render().length }

    val file = Files.createTempFile("siluet-allocations", ".jfr")
    val events = try {
        Recording().use { recording ->
            recording.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s").withStackTrace()
            recording.start()
            repeat(RECORDED_RENDERS) {
                // JFR samples the allocation that fills a thread-local buffer. Every render allocates the same bytes, so
                // without a random shift the same few allocations would be sampled over and over.
                padding = ByteArray(Random.nextInt(MAX_PADDING))
                outputLength += renderer.render().length
            }
            recording.stop()
            recording.dump(file)
        }
        RecordingFile.readAllEvents(file)
            .filter { it.eventType.name == "jdk.ObjectAllocationSample" && it.siluetFrame() != null }
    } finally {
        Files.delete(file)
    }

    println("$workload: ${events.size} samples, ${outputLength / (WARMUP_RENDERS + RECORDED_RENDERS)} characters per render")
    printShares("Allocated type", events) { it.typeName() }
    printShares("Allocated type and nearest Siluet frame", events) { "${it.typeName()} <- ${it.siluetFrame()}" }
}

/** The innermost Siluet method on the stack, or `null` when the benchmark itself allocated. */
private fun RecordedEvent.siluetFrame(): String? {
    val frame = stackTrace?.frames?.firstOrNull { it.method.type.name.startsWith("dev.siluet.") } ?: return null
    if (frame.method.type.name.startsWith("dev.siluet.benchmark.")) {
        return null
    }
    return "${frame.method.type.name.substringAfterLast('.')}.${frame.method.name}"
}

private fun RecordedEvent.typeName(): String {
    return getClass("objectClass").name.replace(Regex("""[$][$]Lambda.*"""), " (lambda)")
}

private fun printShares(title: String, events: List<RecordedEvent>, key: (RecordedEvent) -> String) {
    val total = events.sumOf { it.getLong("weight") }.toDouble()
    println("\n$title")
    events.groupBy(key)
        .mapValues { (_, group) -> group.sumOf { it.getLong("weight") } / total }
        .entries.sortedByDescending { it.value }
        .take(PRINTED_ROWS)
        .forEach { (name, share) -> println("%6.1f%%  %s".format(share * 100, name)) }
}
