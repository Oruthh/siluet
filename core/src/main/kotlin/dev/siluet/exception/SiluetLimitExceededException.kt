package dev.siluet.exception

import dev.siluet.SourceLocation

/**
 * Thrown when a render exceeds one of the limits of the engine: `maxRenderedNodes`, `maxOutputSize`,
 * `renderTimeout`, `maxLoopIterations` or `maxRenderDepth` of [dev.siluet.SiluetConfig].
 *
 * It is a [SiluetViewException], so it points at the place in the view where the limit was reached, and
 * `catch (e: SiluetViewException)` handles it too.
 *
 * @property limitType Which limit was exceeded.
 */
class SiluetLimitExceededException(
    message: String,
    val limitType: LimitType,
    sourceLocation: SourceLocation
): SiluetViewException(message, sourceLocation) {
    enum class LimitType {
        MAX_RENDERED_NODES,
        MAX_OUTPUT_SIZE,
        RENDER_TIMEOUT,
        MAX_LOOP_ITERATIONS,
        MAX_RENDER_DEPTH,
    }
}
