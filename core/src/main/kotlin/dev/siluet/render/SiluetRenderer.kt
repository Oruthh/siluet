package dev.siluet.render

import dev.siluet.SourceLocation
import dev.siluet.adapter.ValueAdapters
import dev.siluet.exception.internal.ComponentViewNotFoundException
import dev.siluet.exception.internal.SectionsGroupNotFoundException
import dev.siluet.blueprint.Template
import dev.siluet.directive.DeclaredDirective
import dev.siluet.exception.SiluetBlueprintException
import dev.siluet.exception.SiluetLimitExceededException
import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.internal.LimitExceededException
import dev.siluet.exception.internal.LoopLimitExceededException
import dev.siluet.exception.internal.RenderBufferOverflowException
import dev.siluet.exception.internal.RenderCancelledException
import dev.siluet.exception.internal.RenderException
import dev.siluet.exception.internal.SectionViewNotFoundException
import dev.siluet.exception.internal.SectionsGroupLoadingException
import dev.siluet.filter.BuiltInFilter
import dev.siluet.filter.DeclaredFilter
import dev.siluet.global.GlobalObjects
import dev.siluet.global.GlobalObjectsReadability
import dev.siluet.global.LocalizationInfo
import dev.siluet.html.CssValue
import dev.siluet.html.EncodedUrl
import dev.siluet.lexer.EmbeddedPosition
import dev.siluet.html.HTMLEscape
import dev.siluet.html.JavaScriptLiteral
import dev.siluet.html.SafeHTML
import dev.siluet.html.TagAttributes
import dev.siluet.html.UrlEncoder
import dev.siluet.html.asSafeHTML
import dev.siluet.html.isHtmlWhitespace
import dev.siluet.lexer.HtmlContext
import dev.siluet.loader.AssetNames
import dev.siluet.pagination.PaginationContext
import dev.siluet.pagination.PaginationSource
import dev.siluet.parser.ComponentNode
import dev.siluet.reflect.CachedReflectionPropertyAccessor
import dev.siluet.parser.DirectiveNode
import dev.siluet.parser.ForNode
import dev.siluet.parser.IfNode
import dev.siluet.parser.PaginateNode
import dev.siluet.parser.PrintNode
import dev.siluet.parser.SectionsNode
import dev.siluet.parser.SiluetNode
import dev.siluet.parser.TextNode
import dev.siluet.reflect.PropertyAccessor
import dev.siluet.render.stack.RenderStack
import dev.siluet.security.SecurityPolicy
import dev.siluet.theme.SiluetTheme
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class SiluetRenderer(
    private val maxLoopIterations: Int,
    private val maxRenderDepth: Int,
    private val maxOutputSize: Int,
    private val maxRenderedNodes: Int,
    private val renderTimeout: Duration?,
    private val strictMode: Boolean,
    private val accessor: PropertyAccessor = CachedReflectionPropertyAccessor(),
    private val filters: Map<String, DeclaredFilter> = emptyMap(),
    private val directives: Map<String, DeclaredDirective> = emptyMap(),
    private val valueAdapters: ValueAdapters = ValueAdapters.EMPTY,
    private val allowedUrlSchemes: Set<String> = setOf("http", "https", "mailto", "tel", "sms"),
    private val timeSource: TimeSource.WithComparableMarks,
    private val securityPolicy: SecurityPolicy
) {
    fun render(
        nodes: List<SiluetNode>,
        model: Any?,
        template: Template,
        theme: SiluetTheme,
        contextBuilder: RenderContext.Builder.() -> Unit = {}
    ): String {
        val renderContextBuilder = RenderContext.Builder().apply (
            contextBuilder
        )

        val renderBudget = RenderBudget(
            maxRenderedNodes = maxRenderedNodes,
            renderTimeout = renderTimeout,
            startedAt = timeSource.markNow()
        )

        val renderContext = renderContextBuilder.build(
            localeRegistry = theme.translations,
            defaultLocale = theme.translations.defaultLocale,
            renderAttributes = theme.renderAttributes,
            valueAdapters = valueAdapters,
            allowedUrlSchemes = allowedUrlSchemes,
            strictMode = strictMode,
            renderBudget = renderBudget
        )

        GlobalObjectsReadability.checkReadable(renderContextBuilder.globalObjectsRegistry.values, securityPolicy)

        val globals = GlobalObjects(
            localization = LocalizationInfo(
                locale = renderContext.locale,
                defaultLocale = theme.translations.defaultLocale,
                availableLocales = theme::availableLocales,
            ),
            registered = theme.globalObjects + renderContextBuilder.globalObjectsRegistry.values,
            renderContext = renderContext
        )

        val buffer = RenderBuffer(
            maxCapacity = maxOutputSize,
            initialCapacity = template.nextBufferCapacity
        )

        val evaluationContext = EvaluationContext(
            root = model,
            globals = globals,
            accessor = accessor,
            filters = filters,
            directives = directives,
            template = template
        )
        val evaluator = ExpressionEvaluator(
            context = evaluationContext,
            renderContext = renderContext,
            strictMode = strictMode
        )

        val renderStack = RenderStack(maxRenderDepth)

        renderNodes(
                nodes = nodes,
                session = RenderSession(
                    theme = theme,
                    renderContext = renderContext,
                    renderStack = renderStack,
                    evaluationContext = evaluationContext,
                    evaluator = evaluator,
                    buffer = buffer,
                    budget = renderBudget
                )
            )

        template.nextBufferCapacity = RenderBuffer.capacityFor(buffer.length)

        return buffer.toString()
    }

    private fun renderNodes(
        nodes: List<SiluetNode>,
        session: RenderSession
    ) {
        for(node in nodes) {
            renderNode(
                node = node,
                session = session
            )
        }
    }

    private fun renderBlock(
        location: SourceLocation,
        nodes: List<SiluetNode>,
        session: RenderSession
    ) {
        session.budget.enterBlock(location)
        try{
            renderNodes(
                nodes = nodes,
                session = session
            )
        } finally {
            session.budget.exitBlock()
        }
    }

    private fun renderNode(
        node: SiluetNode,
        session: RenderSession
    ) {
        session.budget.step(node.sourceLocation)

        try {
            renderNodeContent(node, session)
        } catch (_: RenderBufferOverflowException) {
            throw LimitExceededException(
                "Render limit exceeded: more than $maxOutputSize characters of output (maxOutputSize).",
                SiluetLimitExceededException.LimitType.MAX_OUTPUT_SIZE,
                node.sourceLocation
            )
        } catch (e: RenderCancelledException) {
            throw e.at(node.sourceLocation)
        }
    }

    private fun renderNodeContent(
        node: SiluetNode,
        session: RenderSession
    ) {
        when (node) {
            is TextNode -> session.buffer.append(node.text)
            is PrintNode -> renderPrintNode(node, session)
            is IfNode -> renderIfNode(node, session)
            is ForNode -> renderForNode(node, session)
            is ComponentNode -> renderComponentNode(node, session)
            is SectionsNode -> renderSectionsNode(node, session)
            is PaginateNode -> renderPaginateNode(node, session)
            is DirectiveNode -> renderDirectiveNode(node, session)
        }
    }

    private fun renderPrintNode(
        node: PrintNode,
        session: RenderSession
    ) {
        val value = session.evaluator.applyFilters(
            session.evaluator.evaluate(node.expression),
            node.filters
        )
        val context = node.htmlContext

        when {
            context === HtmlContext.Content -> renderPrintNodeInContent(value, node, session)
            context.embedded.isUrl -> renderPrintNodeInUrl(value, node, session)
            context.isScript -> renderPrintNodeInScript(value, node, session)
            context.isCss -> renderPrintNodeInCss(value, node, session)
            context is HtmlContext.Tag -> renderPrintNodeInTag(value, node, session)
            context is HtmlContext.AttributeValue -> renderPrintNodeInAttributeValue(value, context.quote!!, node, session)
            context is HtmlContext.Comment -> renderPrintNodeInComment(value, node, session)
            else -> renderPrintNodeInContent(value, node, session)
        }
    }

    private fun renderPrintNodeInContent(
        value: Any?,
        node: PrintNode,
        session: RenderSession
    ) {
        val printableValue = printable(value, node, session.renderContext)
        HTMLEscape.escapeTo(printableValue, session.buffer)
    }

    private fun renderPrintNodeInUrl(
        value: Any?,
        node: PrintNode,
        session: RenderSession
    ) {
        val encoded: CharSequence = when {
            node.endsWithFilter(BuiltInFilter.RAW_HTML) && value is SafeHTML -> value
            value is EncodedUrl -> value
            else -> encodeUrl(printable(value, node, session.renderContext), node)
        }

        if(node.htmlContext is HtmlContext.AttributeValue) {
            escapeQuoted(encoded, node.htmlContext.quote!!, session.buffer)
        } else {
            session.buffer.append(encoded)
        }
    }

    private fun renderPrintNodeInScript(
        value: Any?,
        node: PrintNode,
        session: RenderSession
    ) {
        val literal = when {
            node.endsWithFilter(BuiltInFilter.RAW_HTML, BuiltInFilter.JSON) && value is SafeHTML -> {
                value
            }
            node.htmlContext.embedded == EmbeddedPosition.JS_STRING -> {
                escapeInJsString(printable(value, node, session.renderContext))
            }
            else -> try {
                JavaScriptLiteral.of(value) {
                    printable(it, node, session.renderContext)
                }
            } catch (e: IllegalArgumentException) {
                throw RenderException(
                    e.message!!,
                    sourceLocation = node.sourceLocation
                )
            }
        }

        if(node.htmlContext is HtmlContext.AttributeValue) {
            escapeQuoted(literal.asSafeHTML(), node.htmlContext.quote!!, session.buffer)
        } else {
            session.buffer.append(literal)
        }
    }

    private fun renderPrintNodeInCss(
        value: Any?,
        node: PrintNode,
        session: RenderSession
    ) {
        val encoded = when {
            node.endsWithFilter(BuiltInFilter.RAW_HTML) && value is SafeHTML -> value
            else -> {
                val text = printable(value, node, session.renderContext)
                when (node.htmlContext.embedded) {
                    EmbeddedPosition.CSS_STRING -> CssValue.escapeString(text)
                    else -> if (CssValue.isAllowed(text)) {
                        text
                    } else {
                        throw RenderException(
                            "Value can't be printed as a CSS value. Print a color, a number with a unit, a name, " +
                                    "rgb(), rgba(), hsl(), hsla() or var(); for a value you trust use rawHTML.",
                            sourceLocation = node.sourceLocation,
                        )
                    }
                }
            }
        }

        if(node.htmlContext is HtmlContext.AttributeValue) {
            escapeQuoted(encoded.asSafeHTML(), node.htmlContext.quote!!, session.buffer)
        } else {
            session.buffer.append(encoded)
        }
    }

    private fun renderPrintNodeInTag(
        value: Any?,
        node: PrintNode,
        session: RenderSession
    ) {
        val escapedValue = TagAttributes.render(value, strictMode, node.afterWhitespace, node.sourceLocation)
        session.buffer.append(escapedValue)
    }

    private fun renderPrintNodeInAttributeValue(
        value: Any?,
        quote: Char,
        node: PrintNode,
        session: RenderSession
    ) {
        val printableValue = printable(value, node, session.renderContext)

        escapeQuoted(printableValue, quote, session.buffer)
    }

    private fun renderPrintNodeInComment(
        value: Any?,
        node: PrintNode,
        session: RenderSession
    ) {
        val printableValue = printable(value, node, session.renderContext)

        val escapedValue = escapeComment(printableValue)
        session.buffer.append(escapedValue)
    }

    private fun renderIfNode(
        node: IfNode,
        session: RenderSession,
    ) {
        val conditionResult = session.evaluator.isTruthy(session.evaluator.evaluate((node.condition)))
        if(conditionResult) {
            renderBlock(
                location = node.sourceLocation,
                nodes = node.thenBody,
                session = session
            )
        } else if(node.elseBody != null) {
            renderBlock(
                location = node.sourceLocation,
                nodes = node.elseBody,
                session = session
            )
        }
    }

    private fun renderForNode(
        node: ForNode,
        session: RenderSession,
    ) {
        val collection = session.evaluator.evaluate(node.collectionExpression)
        val items = try{
            toIterable(collection)
        } catch (e: IllegalArgumentException) {
            throw RenderException(
                e.message!!,
                sourceLocation = node.sourceLocation
            )
        }

        if(items is Collection<*> && items.size > maxLoopIterations) {
            throw LoopLimitExceededException(
                maxLoopIterations,
                sourceLocation = node.sourceLocation
            )
        }

        session.evaluationContext.pushScope()
        try {
            var iterations = 0

            for (item in items) {
                if(++iterations > maxLoopIterations) {
                    throw LoopLimitExceededException(
                        maxLoopIterations,
                        sourceLocation = node.sourceLocation
                    )
                }

                session.budget.step(node.sourceLocation)

                session.evaluationContext.setLocal(node.variableName, item)

                renderBlock(
                    location = node.sourceLocation,
                    nodes = node.body,
                    session = session
                )
            }
        } finally {
            session.evaluationContext.popScope()
        }
    }

    private fun renderComponentNode(
        node: ComponentNode,
        session: RenderSession,
    ){
        val componentNameValue = session.evaluator.evaluate(node.componentName)
            ?: throw RenderException(
                "Component name evaluated to null",
                sourceLocation = node.sourceLocation
            )

        val componentName = printableName(componentNameValue, node.sourceLocation)

        if(!AssetNames.isValid(componentName)) {
            throw RenderException(AssetNames.invalidMessage("component", componentName), node.sourceLocation)
        }

        val componentView = try {
            session.theme.getComponentView(componentName)
        } catch (e: ComponentViewNotFoundException) {
            throw RenderException(
                e.message!!,
                sourceLocation = node.sourceLocation
            )
        }

        val properties = node.properties.mapValues {
            session.evaluator.evaluate(it.value)
        }

        val componentEvaluationContext = EvaluationContext(
            root = properties,
            globals = session.evaluationContext.globals,
            accessor = accessor,
            filters = filters,
            directives = directives,
            template = session.evaluationContext.template
        )

        val componentEvaluator = ExpressionEvaluator(
            context = componentEvaluationContext,
            renderContext = session.renderContext,
            strictMode = strictMode
        )

        session.renderStack.withFrame(
            sourceName = componentView.sourceName,
            callSite = node.sourceLocation
        ){
            renderNodes(
                nodes = componentView.ast,
                session = session.copy(
                    evaluationContext = componentEvaluationContext,
                    evaluator = componentEvaluator
                )
            )
        }
    }

    private fun renderSectionsNode(
        node: SectionsNode,
        session: RenderSession,
    ) {
        val sectionsGroupName = if(node.sectionsGroupName != null) {
            val groupNameValue = session.evaluator.evaluate(node.sectionsGroupName)
                ?: throw RenderException(
                    "Sections group name evaluated to null",
                    sourceLocation = node.sourceLocation
                )

            val groupName = printableName(groupNameValue, node.sourceLocation)
            if(!AssetNames.isValid(groupName)) {
                throw RenderException(AssetNames.invalidMessage("section group", groupName), node.sourceLocation)
            }
            groupName
        } else {
            null
        }

        val sections = if(sectionsGroupName != null) {
            try{
                session.theme.getSectionsGroup(sectionsGroupName).sections
            } catch (e: SectionsGroupNotFoundException) {
                throw RenderException(
                    e.message!!,
                    sourceLocation = node.sourceLocation
                )
            } catch (e: SectionsGroupLoadingException) {
                throw SiluetBlueprintException(
                    e.message!!,
                    sourceName = e.sourceName
                )
            }
        } else {
            session.evaluationContext.template.sections
        }

        for(section in sections) {
            val sectionView = try {
                session.theme.getSectionView(section.name)
            } catch (e: SectionViewNotFoundException) {
                throw RenderException(
                    e.message!!,
                    sourceLocation = node.sourceLocation
                )
            }

            session.renderStack.withFrame(
                sourceName = sectionView.sourceName,
                callSite = node.sourceLocation
            ) {
                session.evaluationContext.pushScope()
                session.evaluationContext.setLocal("section", section)
                try{
                    this.renderNodes(
                        nodes = sectionView.ast,
                        session = session
                    )
                } finally {
                    session.evaluationContext.popScope()
                }
            }
        }
    }

    private fun renderPaginateNode(
        node: PaginateNode,
        session: RenderSession,
    ) {
        val rawCollection = session.evaluator.evaluate(node.collectionExpression)
        val variableName = node.variableName

        val rawPageSize = session.evaluator.evaluate(node.pageSizeExpression)

        val pageSize = (rawPageSize as? Number)?.toInt()?.coerceAtLeast(1) ?: 10

        val name = node.pageParamNameExpression?.let {
            (session.evaluator.evaluate(it) as? String)?.takeIf(String::isNotBlank)
                ?: throw RenderException(
                    "'pageParamName' must be a non-empty text",
                    sourceLocation = it.sourceLocation
                )
        }

        val request = name?.let {
            session.renderContext.pagination
                ?: throw RenderException(
                    "'pageParamName' needs a PaginationRequest. Set 'pagination' in the options of the render.",
                    sourceLocation = node.sourceLocation
                )
        }

        val requestedPage = if(name != null && request != null) {
            request.page(name) ?: 1
        } else {
            val pageNumberExpression = node.pageNumberExpression!!
            (session.evaluator.evaluate(pageNumberExpression) as? Number)?.toInt()
                ?: throw RenderException(
                    "Page must be an integer",
                    sourceLocation = pageNumberExpression.sourceLocation
                )
        }

        val currentPage = requestedPage.coerceAtLeast(1)

        val fetchedPage = when(rawCollection) {
            null -> PaginationContext.of(emptyList(), currentPage, pageSize, 0)
            is PaginationSource<*> -> rawCollection.fetchPage(currentPage, pageSize)
            is Collection<*> -> paginate(rawCollection, currentPage, pageSize)
            is Array<*> -> paginate(rawCollection.asList(), currentPage, pageSize)
            else -> throw RenderException(
                "Value of type '${rawCollection.javaClass.name}' cannot be used in @paginate. " +
                        "Pass a list, another collection or an array, or a PaginationSource that loads one page.",
                sourceLocation = node.sourceLocation
            )
        }

        val paginationContext = if(name != null && request != null) {
            fetchedPage.withUrls { page -> request.url(name, page) }
        } else {
            fetchedPage
        }

        session.evaluationContext.pushScope()
        try {
            session.evaluationContext.setLocal(variableName, paginationContext)
            renderBlock(
                location = node.sourceLocation,
                nodes = node.body,
                session = session
            )
        } finally {
            session.evaluationContext.popScope()
        }
    }

    private fun renderDirectiveNode(
        node: DirectiveNode,
        session: RenderSession,
    ) {
        val directive = session.evaluationContext.directives[node.name]
            ?: throw RenderException(
                "Unknown directive: @${node.name}",
                sourceLocation = node.sourceLocation
            )

        val args = node.arguments.map { session.evaluator.evaluate(it) }
        val namedArgs = node.namedArguments.mapValues { session.evaluator.evaluate(it.value) }

        var blockFailure: Throwable? = null

        val bodySupplier: (() -> String)? = node.body?.let { bodyNodes -> {
            try{
                val bodyBuffer = RenderBuffer(
                    maxCapacity = session.buffer.remaining,
                    initialCapacity = 256
                )

                renderBlock(
                    location = node.sourceLocation,
                    nodes = bodyNodes,
                    session = session.copy(
                        buffer = bodyBuffer
                    )
                )
                bodyBuffer.toString()
            } catch (e: Throwable) {
                blockFailure = e
                throw e
            }
        }}

        try{
            directive.execute(args, namedArgs, bodySupplier, session.renderContext, session.buffer)
        } catch (e: SiluetSecurityException) {
            if(e.sourceLocation != null) {
                throw e
            }

            throw SiluetSecurityException(
                e.rawMessage,
                sourceLocation = node.sourceLocation
            )
        } catch (e: Exception) {
            if(e === blockFailure || e is RenderBufferOverflowException || e is RenderCancelledException) {
                throw e
            }

            throw RenderException(
                "Directive '${node.name}' failed: ${e.message ?: e::class.simpleName}",
                sourceLocation = node.sourceLocation,
            )
        }
    }

    private fun toIterable(value: Any?): Iterable<*> {
        return when (value) {
            null -> emptyList<Any?>()
            is Iterable<*> -> value
            is Array<*> -> value.asIterable()
            is Map<*, *> -> value.entries
            is Sequence<*> -> value.asIterable()
            else -> throw IllegalArgumentException("Value of type '${value.javaClass.name}' cannot be iterated in @for")
        }
    }

    private fun paginate(items: Collection<*>, currentPage: Int, pageSize: Int): PaginationContext<*> {
        val offset = ((currentPage - 1L) * pageSize).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return PaginationContext.of(items.drop(offset).take(pageSize), currentPage, pageSize, items.size)
    }

    private fun printableName(value: Any, location: SourceLocation): String {
        return try {
            PrintableText.of(value).toString()
        } catch (e: SiluetSecurityException) {
            throw SiluetSecurityException(e.rawMessage, sourceLocation = location)
        }
    }

    private fun printable(value: Any?, node: PrintNode, renderContext: RenderContext): CharSequence {
        return try{
            PrintableText.of(value)
        } catch (_: SiluetSecurityException) {
            val value = value!!
            val suggestedFilters = filters.values
                .filter { it.accepts(value, renderContext.adapters) }
                .map { it.name }

            throw SiluetSecurityException(
                PrintableText.exceptionMessage(value, suggestedFilters),
                sourceLocation = node.sourceLocation,
            )
        }
    }

    private fun escapeQuoted(text: CharSequence, quote: Char, output: Appendable) {
        if(text !is SafeHTML) {
            HTMLEscape.escapeTo(text, output)
            return
        }
        val escaped = text.toString().replace(quote.toString(), if(quote == '"') "&quot;" else "&#39;")
        output.append(escaped)
    }

    private fun encodeUrl(text: CharSequence, node: PrintNode): CharSequence {
        return when(node.htmlContext.embedded) {
            EmbeddedPosition.URL_START -> checkedStart(text, node)
            EmbeddedPosition.URL_PATH -> UrlEncoder.path(text, false)
            EmbeddedPosition.URL_PATH_AFTER_SLASH -> UrlEncoder.path(text, true).ifEmpty { "." }
            EmbeddedPosition.SRCSET_START -> srcset(text, node)
            EmbeddedPosition.PING_START -> text.split(' ', '\t', '\n', '\r', '\u000C').filter {
                it.isNotEmpty()
            }.joinToString(" ") {
                checkedStart(it, node)
            }
            EmbeddedPosition.SRCSET_DESCRIPTOR -> UrlEncoder.component(text)
            else -> UrlEncoder.component(text)
        }
    }

    private fun srcset(text: CharSequence, node: PrintNode): CharSequence {
        return parseSrcset(text.toString()).joinToString(", ") { (url, descriptors) ->
            val checked = checkedStart(url, node)
            if(checked == UrlEncoder.INVALID_URL || descriptors.any { !SRCSET_DESCRIPTOR.matches(it) }) {
                if(strictMode && checked != UrlEncoder.INVALID_URL) {
                    throw RenderException(
                        "Invalid srcset descriptor in '$url'.",
                        sourceLocation = node.sourceLocation
                    )
                }
                UrlEncoder.INVALID_URL
            } else {
                (listOf(checked) + descriptors).joinToString(" ")
            }
        }
    }

    private fun checkedStart(text: CharSequence, node: PrintNode): String {
        return when(val result = UrlEncoder.start(text, allowedUrlSchemes)) {
            is UrlEncoder.Start.Allowed -> result.url
            is UrlEncoder.Start.Rejected -> {
                if(strictMode) {
                    throw RenderException(
                        "URL scheme '${result.scheme}' is not allowed in '${urlPlace(node)}'.",
                        sourceLocation = node.sourceLocation,
                    )
                }
                UrlEncoder.INVALID_URL
            }
        }
    }

    private fun urlPlace(node: PrintNode): String {
        return when(val context = node.htmlContext) {
            is HtmlContext.AttributeValue -> context.attributeName
            else -> "url()"
        }
    }

    private fun parseSrcset(text: String): List<Pair<String, List<String>>> {
        val candidates = mutableListOf<Pair<String, List<String>>>()
        var i = 0;
        while (true) {
            while (i < text.length && (text[i].isHtmlWhitespace() || text[i] == ',')) {
                i++
            }
            if(i >= text.length) {
                return candidates
            }
            val urlStart = i
            while (i < text.length && !text[i].isHtmlWhitespace()) {
                i++
            }
            val url = text.substring(urlStart, i)
            if(url.endsWith(",")) {
                candidates += url.trimEnd(',') to emptyList()
                continue
            }
            val descriptorStart = i
            while (i < text.length && text[i] != ',') {
                i++
            }
            candidates += url to text.substring(descriptorStart, i).split(' ', '\t', '\n', '\r', '\u000C').filter {
                it.isNotEmpty()
            }
        }
    }

    private fun escapeComment(text: CharSequence): String {
        return HTMLEscape.escape(text).replace("-", "&#45;")
    }

    private fun escapeInJsString(text: CharSequence): String {
        val escaped = JavaScriptLiteral.escapeString(text)
        return if(escaped.startsWith('{')) "\\u007B" + escaped.substring(1) else escaped
    }

    companion object {
        private val SRCSET_DESCRIPTOR = Regex("\\d*\\.?\\d+[wxh]")
    }
}
