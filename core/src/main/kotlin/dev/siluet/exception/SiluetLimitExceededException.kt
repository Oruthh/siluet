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
    /** The limit of [dev.siluet.SiluetConfig] that a render exceeded. */
    enum class LimitType {
        /** [dev.siluet.SiluetConfig.maxRenderedNodes]: nodes and loop iterations of the whole render. */
        MAX_RENDERED_NODES,

        /** [dev.siluet.SiluetConfig.maxOutputSize]: characters of output of the whole render. */
        MAX_OUTPUT_SIZE,

        /** [dev.siluet.SiluetConfig.renderTimeout]: time of the whole render. */
        RENDER_TIMEOUT,

        /** [dev.siluet.SiluetConfig.maxLoopIterations]: iterations of one `@for` loop. */
        MAX_LOOP_ITERATIONS,

        /** [dev.siluet.SiluetConfig.maxRenderDepth]: nesting of components and sections. */
        MAX_RENDER_DEPTH,
    }
}
