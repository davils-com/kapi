/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.openapi.bundle

import com.davils.kaml.core.limit.YamlLimits
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.collection.associateByKeyed
import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.core.collection.toKeyedMap
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.info.Tag
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.path.PathItemBuilder
import com.davils.kapi.spec.openapi.read.reference.ReferenceKind
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kapi.spec.openapi.resolve
import com.davils.kapi.spec.openapi.write.DocumentWriter
import com.davils.kapi.spec.schema.JsonSchema
import com.davils.kapi.spec.schema.YamlConversion
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val DOCUMENT: String = "document"

private const val OPERATIONS: String = "operations"

private const val PLACE: String = "place"

private const val USES: String = "uses"

private const val TAG: String = "${Keys.TAGS}/"

internal class DocumentBundle(
    private val document: Document,
    operations: Map<String, JsonPointer>,
    refuse: (message: String, location: Location?) -> Unit,
) {
    private val names: Map<String, String> = operations.entries.associateKeyed { [name, place] -> place.text to name }

    private val catalogue: ComponentCatalogue = ComponentCatalogue(document)

    private val families: SchemaFamilies = SchemaFamilies(catalogue)

    private val edition: BundledEdition = BundledEdition(document, catalogue, refuse)

    private val writer: DocumentWriter = DocumentWriter(document, edition)

    private val tags: Map<String, Tag> = document.tags.associateByKeyed(Tag::name)

    private val usedTags: OrderedSet<String> = OrderedSet()

    private val described: MutableMap<String, JsonElement> = KeyedMap()

    private val uses: MutableMap<String, JsonElement> = KeyedMap()

    fun content(): JsonObject {
        val paths = paths()
        val components = mapOf(Keys.COMPONENTS to components()).filterValues { section -> section.isNotEmpty() }
        val head = writer.head(document, document.tags.filter { tag -> tag.name in usedTags })
        val whole = jsonOf(head).jsonObject + (Keys.PATHS to paths) + components
        return JsonObject(
            mapOf(
                DOCUMENT to JsonObject(whole),
                OPERATIONS to JsonObject(described),
                USES to JsonObject(uses),
            ),
        )
    }

    private fun paths(): JsonObject {
        val items = document.paths?.items.orEmpty()
        val written = items.entries.mapNotNull { [template, item] ->
            pathItem(template.value, document.resolve(item))?.let { content -> template.value to content }
        }
        return JsonObject(written.toKeyedMap())
    }

    private fun pathItem(template: String, item: PathItem): JsonObject? {
        val all = PlacedOperation.of(item)
        val kept = all.filter { placed -> pointerOf(template, placed) in names }
        if (kept.isEmpty()) return null
        val [shared, sharedUses] = edition.tracked { shared(item, isWhole = kept.size == all.size) }
        val written = kept.map { placed -> placed.place to operation(template, placed, sharedUses) }
        val [fixed, additional] = written.partition { [place, _] -> place.size == 1 }
        val others = JsonObject(additional.associateKeyed { [place, content] -> place.last() to content })
        val nested = mapOf(Keys.ADDITIONAL_OPERATIONS to others).filterValues { section -> section.isNotEmpty() }
        return JsonObject(shared + fixed.associateKeyed { [place, content] -> place.last() to content } + nested)
    }

    private fun shared(item: PathItem, isWhole: Boolean): JsonObject {
        val builder = PathItemBuilder()
        builder.summary = item.summary.takeIf { isWhole }
        builder.description = item.description.takeIf { isWhole }
        builder.parameters.addAll(item.parameters)
        return jsonOf(writer.pathItem(builder.build())).jsonObject
    }

    private fun operation(template: String, placed: PlacedOperation, shared: List<String>): JsonObject {
        val [content, own] = edition.tracked { contentOf(placed) }
        val declared = placed.operation.tags.filter { name -> name in tags }
        declared.forEach(::useTag)
        val used = shared + own + declared.map { name -> TAG + name }
        described[names.getValue(pointerOf(template, placed))] = JsonObject(
            mapOf(PLACE to texts(listOf(template) + placed.place), USES to texts(used.distinct())),
        )
        return content
    }

    private fun contentOf(placed: PlacedOperation): JsonObject {
        val item = jsonOf(writer.pathItem(placed.alone))
        val written = placed.place.fold(item) { parent, name -> parent.jsonObject.getValue(name) }
        val inherited = document.security.takeIf { placed.operation.security == null }.orEmpty()
        val security = listOf(inherited).filter { requirements -> requirements.isNotEmpty() }
        return JsonObject(
            written.jsonObject + security.map { found -> Keys.SECURITY to jsonOf(writer.requirements(found)) },
        )
    }

    private fun useTag(name: String) {
        var next: String? = name
        while (next != null && usedTags.add(next)) {
            val parent = tags.getValue(next).parent?.takeIf { found -> found in tags }
            parent?.let { found -> uses[TAG + next] = texts(listOf(TAG + found)) }
            next = parent
        }
    }

    private fun components(): JsonObject {
        val written = mutableListOf<Pair<ComponentName, JsonElement>>()
        var next = edition.next()
        while (next != null) {
            written += next to component(next)
            next = edition.next()
        }
        val sections = written.groupBy { [name, _] -> name.kind }
        val kept = ReferenceKind.entries.filter { kind -> kind in sections }
        return JsonObject(kept.associate { kind -> kind.section to section(sections.getValue(kind)) })
    }

    private fun section(components: List<Pair<ComponentName, JsonElement>>): JsonObject {
        val sorted = components.sortedBy { [name, _] -> name.name }
        return JsonObject(sorted.associateKeyed { [name, content] -> name.name to content })
    }

    private fun component(name: ComponentName): JsonElement {
        val [content, used] = edition.tracked {
            families.descendantsOf(name).forEach(edition::use)
            jsonOf(writer.component(name.kind, catalogue.contentOf(name)))
        }
        if (used.isNotEmpty()) uses[name.key] = texts(used)
        return content
    }

    private fun pointerOf(template: String, placed: PlacedOperation): String {
        val pointer = JsonPointer.of(listOf(Keys.PATHS, template) + placed.place)
        return pointer.text
    }

    private fun texts(values: List<String>): JsonArray = JsonArray(values.map(::JsonPrimitive))

    private fun jsonOf(node: YamlNode): JsonElement {
        val conversion = JsonSchema.json(node, maximumDepth = YamlLimits.HARD_DEPTH, maximumNodes = Int.MAX_VALUE)
        val converted = conversion as? YamlConversion.Converted
        return checkNotNull(converted) { "A document that was read is no JSON: $conversion" }.json
    }
}
