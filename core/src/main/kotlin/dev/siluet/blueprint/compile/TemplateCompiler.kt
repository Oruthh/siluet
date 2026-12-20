package dev.siluet.blueprint.compile

import dev.siluet.blueprint.Template
import dev.siluet.blueprint.definition.TemplateDefinition
import dev.siluet.loader.SiluetAsset

internal object TemplateCompiler {
    fun compile(definition: TemplateDefinition, asset: SiluetAsset): Template {
        return Template(
            layout = definition.layout,
            sections = SectionsCompiler.compile(definition.sections, definition.sectionsOrder),
            sourceName = asset.sourceName
        )
    }
}