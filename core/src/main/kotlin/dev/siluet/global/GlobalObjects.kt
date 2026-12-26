package dev.siluet.global

import dev.siluet.exception.SiluetException
import dev.siluet.exception.internal.GlobalObjectFailedException
import dev.siluet.exception.internal.RenderCancelledException
import dev.siluet.exception.internal.RenderException
import dev.siluet.reflect.PropertyLookup
import dev.siluet.render.RenderContext

internal class GlobalObjects(
    private val localization: LocalizationInfo,
    private val registered: Map<String, GlobalValue>,
    private val renderContext: RenderContext,
) {
    private val computed = HashMap<String, Any?>()

    fun resolve(name: String): PropertyLookup {
        return when {
            name == BuiltInGlobalObject.LOCALIZATION.globalName -> PropertyLookup.Found(localization)
            registered.containsKey(name) -> {
                when (val globalValue = registered.getValue(name)) {
                    is GlobalValue.Eager -> PropertyLookup.Found(globalValue.value)
                    is GlobalValue.Lazy -> {
                        if(computed.containsKey(name)) {
                            PropertyLookup.Found(computed[name])
                        } else {
                            val value = try {
                                globalValue.value(renderContext)
                            } catch (e: SiluetException) {
                                throw e
                            } catch (e: RenderCancelledException) {
                                throw e
                            } catch (e: Exception) {
                                throw GlobalObjectFailedException("Global object '\$$name' failed: ${e.message ?: e::class.simpleName}")
                            }
                            computed[name] = value
                            PropertyLookup.Found(value)
                        }
                    }
                }
            }
            else -> PropertyLookup.Missing
        }
    }
}
