package dev.siluet.ktor.support

import dev.siluet.loader.SiluetAsset
import dev.siluet.loader.SiluetAssetLoader
import java.util.concurrent.atomic.AtomicInteger

/** [SiluetAssetLoader] that counts how often layouts are loaded, to see when a theme parses its views again. */
internal class CountingAssetLoader(private val delegate: SiluetAssetLoader) : SiluetAssetLoader by delegate {
    val layoutLoads = AtomicInteger()

    override fun loadLayout(name: String): SiluetAsset? {
        layoutLoads.incrementAndGet()
        return delegate.loadLayout(name)
    }
}
