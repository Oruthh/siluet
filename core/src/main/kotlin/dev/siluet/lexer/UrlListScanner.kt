package dev.siluet.lexer

import dev.siluet.html.isHtmlWhitespace

internal class UrlListScanner(
    private val srcset: Boolean
) {
    private enum class State {
        BETWEEN,
        URL,
        DESCRIPTOR
    }

    private var state = State.BETWEEN
    private var candidate = UrlScanner()
    private var started = false
    private var printPending = false

    val position: EmbeddedPosition
        get() = when(state) {
            State.BETWEEN -> if(started) {
                EmbeddedPosition.URL_START
            } else if(srcset) {
                EmbeddedPosition.SRCSET_START
            } else {
                EmbeddedPosition.PING_START
            }
            State.URL -> candidate.position
            State.DESCRIPTOR -> EmbeddedPosition.SRCSET_DESCRIPTOR
        }

    fun print() {
        applyPendingPrint()
        printPending = true
    }

    fun advance(c: Char, next: Char): Boolean {
        applyPendingPrint()
        when(state) {
            State.BETWEEN -> {
                if(c.isHtmlWhitespace() || (srcset && c == ',')) {
                    return true
                }
                started = true
                state = State.URL
                candidate = UrlScanner()
                return candidate.advance(c)
            }
            State.URL -> {
                if(c.isHtmlWhitespace()) {
                    state = if(srcset) {
                        State.DESCRIPTOR
                    } else {
                        State.BETWEEN
                    }
                    return true
                }
                if(srcset && c == ',' && (next.isHtmlWhitespace() || next == '\u0000')) {
                    state = State.BETWEEN
                    return true
                }
                return candidate.advance(c)
            }
            State.DESCRIPTOR -> {
                if(c == ',') {
                    state = State.BETWEEN
                }
                return true
            }
        }
    }

    private fun applyPendingPrint() {
        if(!printPending) {
            return
        }
        printPending = false
        when(state) {
            State.BETWEEN -> {
                started = true
                state = State.URL
                candidate = UrlScanner()
                candidate.print()
            }
            State.URL -> candidate.print()
            State.DESCRIPTOR -> {}
        }
    }
}
