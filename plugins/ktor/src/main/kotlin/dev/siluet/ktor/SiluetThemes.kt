package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.theme.SiluetTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async

/**
 * The themes kept by [SiluetKtor], read with [siluetThemes].
 *
 * A theme is created by [SiluetKtorConfig.themeFactory] the first time a call needs its key, and kept until it is
 * dropped with [remove] or [clear], or as the least recently used one when more than [SiluetKtorConfig.maxThemes]
 * themes are kept. With [SiluetKtorConfig.theme] there is one theme, under an internal key.
 *
 * ### Example:
 * ```kotlin
 * // a tenant edited its templates
 * application.siluetThemes.invalidate(tenantId)
 *
 * // a tenant changed settings that its theme was created with, or was deleted
 * application.siluetThemes.remove(tenantId)
 * ```
 */
class SiluetThemes internal constructor(
    private val engine: Siluet,
    private val factory: suspend (key: String, siluet: Siluet) -> SiluetTheme,
    private val maxThemes: Int,
    private val scope: CoroutineScope
) {
    private val lock = Any()

    private val entries = object : LinkedHashMap<String, Deferred<SiluetTheme>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Deferred<SiluetTheme>>) =
            size > maxThemes
    }

    /** The theme of [key], or `null` if it is not created yet. Never creates a theme. */
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun get(key: String): SiluetTheme? {
        val deferred = synchronized(lock) {
            entries[key]
        } ?: return null

        return if (deferred.isCompleted && !deferred.isCancelled) {
            deferred.getCompleted()
        } else {
            null
        }
    }

    /**
     * Clears the caches of the theme of [key] and keeps the theme, so its next render reads the edited assets.
     * Does nothing if the theme is not created.
     */
    fun invalidate(key: String) {
        get(key)?.clearCache()
    }

    /** Drops the theme of [key]; the next call that needs it creates it again with the factory. */
    fun remove(key: String) {
        synchronized(lock) {
            entries.remove(key)
        }
    }

    /** Drops all themes. */
    fun clear() {
        synchronized(lock) {
            entries.clear()
        }
    }

    internal suspend fun getOrCreate(key: String): SiluetTheme {
        val deferred = synchronized(lock) {
            entries.getOrPut(key) {
                scope.async(start = CoroutineStart.LAZY) {
                    factory(key, engine)
                }
            }
        }

        return try {
            deferred.await()
        } catch (e: Throwable) {
            if (deferred.isCompleted) {
                synchronized(lock) {
                    if (entries[key] === deferred) {
                        entries.remove(key)
                    }
                }
            }
            throw e
        }
    }

    companion object {
        internal const val DEFAULT_THEME_KEY = "default"
    }
}
