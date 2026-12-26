package dev.siluet.render

import dev.siluet.SourceLocation
import dev.siluet.exception.SiluetLimitExceededException
import dev.siluet.exception.internal.LimitExceededException
import dev.siluet.exception.internal.RenderCancelledException
import dev.siluet.exception.internal.RenderException
import dev.siluet.parser.SiluetParser
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration

internal class RenderBudget(
    private val maxRenderedNodes: Int,
    private val renderTimeout: Duration?,
    private val startedAt: ComparableTimeMark
) {
    private var nodes = 0
    private var blocks = 0

    fun step(location: SourceLocation) {
        cancellation()?.let {
            throw it.at(location)
        }

        nodes++
        if(nodes > maxRenderedNodes) {
            throw LimitExceededException(
                "Render limit exceeded: more than $maxRenderedNodes rendered nodes (maxRenderedNodes).",
                SiluetLimitExceededException.LimitType.MAX_RENDERED_NODES,
                location
            )
        }
    }

    fun enterBlock(location: SourceLocation) {
        if(++blocks > SiluetParser.MAX_BLOCK_DEPTH) {
            blocks--
            throw RenderException(
                SiluetParser.BLOCKS_TOO_DEEP,
                sourceLocation = location
            )
        }
    }

    fun exitBlock() {
        blocks--
    }

    fun checkCancelled() {
        cancellation()?.let {
            throw it
        }
    }

    private fun cancellation(): RenderCancelledException? {
        if(Thread.currentThread().isInterrupted) {
            return RenderCancelledException("Render interrupted.")
        }
        if(renderTimeout != null && startedAt.elapsedNow() > renderTimeout) {
            return RenderCancelledException(
                "Render limit exceeded: rendering took longer than $renderTimeout (renderTimeout).",
                SiluetLimitExceededException.LimitType.RENDER_TIMEOUT
            )
        }
        return null
    }
}
