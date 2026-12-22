package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import dev.siluet.loader.SiluetAsset
import dev.siluet.loader.SiluetAssetLoader
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.server.routing.get
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

/**
 * Rendering runs on the plugin's dispatcher, so an asset loader that blocks (e.g. reading templates from a database)
 * does not block the threads that handle other calls.
 */
class SiluetKtorDispatcherTest {

    /** Loader whose `slow` layout blocks until [release] is counted down. */
    private class BlockingAssetLoader(
        private val release: CountDownLatch,
        private val delegate: SiluetAssetLoader,
    ) : SiluetAssetLoader by delegate {
        override fun loadLayout(name: String): SiluetAsset? {
            if (name == "slow") {
                release.await(10, TimeUnit.SECONDS)
            }
            return delegate.loadLayout(name)
        }
    }

    @Test
    fun `blocking asset loader does not block other calls`() = testApplication {
        val release = CountDownLatch(1)
        val siluet = Siluet { defaultLocale = Locale.ENGLISH }
        install(SiluetKtor) {
            engine = siluet
            theme = siluet.theme {
                assetLoader = BlockingAssetLoader(
                    release,
                    InMemoryAssetLoader(
                        mapOf(
                            "templates/slow.json" to """{ "layout": "slow" }""",
                            "layouts/slow.html" to "<p>slow</p>",
                            "templates/fast.json" to """{ "layout": "fast" }""",
                            "layouts/fast.html" to "<p>fast</p>",
                        )
                    ),
                )
            }
        }
        routing {
            get("/slow") { call.respondSiluet("slow", emptyMap<String, Any>()) }
            get("/fast") { call.respondSiluet("fast", emptyMap<String, Any>()) }
        }

        coroutineScope {
            val slow = async { client.get("/slow").bodyAsText() }

            val fast = withTimeout(5_000) { client.get("/fast").bodyAsText() }
            assertEquals("<p>fast</p>", fast)

            release.countDown()
            assertEquals("<p>slow</p>", slow.await())
        }
    }
}
