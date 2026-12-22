package dev.siluet.ktor

import dev.siluet.render.RenderContext
import dev.siluet.theme.SiluetTheme
import io.ktor.server.application.ApplicationCall
import kotlinx.coroutines.CoroutineDispatcher
import java.time.ZoneId
import java.util.Locale

internal class SiluetKtorRuntime(
    val themes: SiluetThemes,
    val themeKey: suspend (ApplicationCall) -> String?,
    val dispatcher: CoroutineDispatcher,
    val localeResolver: suspend (ApplicationCall, SiluetTheme) -> Locale?,
    val zoneIdResolver: (suspend (ApplicationCall) -> ZoneId?)?,
    val contextBuilder: (RenderContext.Builder.(ApplicationCall) -> Unit)?,
    val developmentMode: Boolean,
)
