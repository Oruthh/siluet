package dev.siluet.loader

import dev.siluet.exception.internal.TemplateNotFoundException
import dev.siluet.blueprint.Template
import dev.siluet.blueprint.compile.TemplateCompiler
import dev.siluet.blueprint.definition.TemplateDefinition
import dev.siluet.cache.CacheKey
import dev.siluet.cache.ThemeCache
import dev.siluet.exception.internal.SectionsCompilationException
import dev.siluet.exception.internal.TemplateLoadingException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal class SiluetTemplateLoader(
    val assetLoader: SiluetAssetLoader,
    val json: Json,
    val cache: ThemeCache,
) {
    fun getOrCompileTemplate(templateName: String): Template {
        return cache.computeIfAbsent(CacheKey.Template(templateName)){
            compileTemplate(templateName)
        }
    }
    private fun compileTemplate(templateName: String): Template {
        val asset = assetLoader.loadTemplate(templateName)
            ?: throw TemplateNotFoundException(templateName)

        val definition = try {
            json.decodeFromString<TemplateDefinition>(asset.content)
        } catch (e: SerializationException) {
            throw TemplateLoadingException("Invalid JSON: ${e.message}", asset.sourceName)
        } catch (_: StackOverflowError) {
            throw TemplateLoadingException("JSON is nested too deeply.", asset.sourceName)
        }

        if(!AssetNames.isValid(definition.layout)) {
            throw TemplateLoadingException(AssetNames.invalidMessage("layout", definition.layout), asset.sourceName)
        }
        definition.sections.values.forEach {
            if(!AssetNames.isValid(it.name)) {
                throw TemplateLoadingException(AssetNames.invalidMessage("section", it.name), asset.sourceName)
            }
        }

        return try{
            TemplateCompiler.compile(definition, asset)
        } catch (e: SectionsCompilationException) {
            throw TemplateLoadingException(e.message!!, asset.sourceName)
        }
    }
}