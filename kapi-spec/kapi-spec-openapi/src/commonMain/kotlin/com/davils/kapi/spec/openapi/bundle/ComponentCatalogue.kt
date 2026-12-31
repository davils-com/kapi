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

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.component.Components
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinitionBuilder
import com.davils.kapi.spec.openapi.read.reference.ReferenceKind
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kapi.spec.openapi.validation.ComponentRules
import com.davils.kore.core.annotation.DavilsInternal

private const val SLASH: Char = '/'

private const val DOT: Char = '.'

private const val REPLACEMENT: Char = '_'

internal class ComponentCatalogue(private val document: Document) {
    val place: DocumentUri = document.location?.document ?: DocumentUri.MEMORY

    private val names: MutableMap<Target, ComponentName> = KeyedMap()

    private val origins: MutableMap<String, MutableList<Target>> = KeyedMap()

    private val contents: MutableMap<String, Referable<Element>> = KeyedMap()

    val declared: List<ComponentName>

    init {
        val written = ReferenceKind.entries.flatMap { kind -> contentsOf(kind) }
        val [valid, invalid] = written.partition { [name, _] -> ComponentRules.isName(name.name) }
        declared = valid.map { [name, content] -> adopted(written = name, name = name, content = content) } +
            invalid.map { [written, content] ->
                adopted(written = written, name = claimed(written.kind, written.name), content = content)
            }
        declared.forEach(::merge)
    }

    fun contentOf(name: ComponentName): Referable<Element> = contents.getValue(name.key)

    fun schemaOf(name: ComponentName): Schema? {
        val content = contentOf(name) as? Referable.Inline
        return content?.value as? Schema
    }

    fun nameOf(kind: ReferenceKind, name: String): ComponentName? = names[targetOf(kind, name)]

    fun targetsOf(name: ComponentName): List<Target> = origins[name.key].orEmpty()

    fun nameOf(target: Target): ComponentName? = names[target]

    fun hoisted(target: Target, element: Element): ComponentName {
        val kind = ReferenceKind.entries.first { candidate -> candidate.type.isInstance(element) }
        val address = target.document.value
        val file = address.substringAfterLast(SLASH)
        val name = claimed(kind, target.pointer.last ?: file.substringBeforeLast(DOT))
        bind(target, name)
        contents[name.key] = Referable.Inline(element)
        return name
    }

    private fun adopted(written: ComponentName, name: ComponentName, content: Referable<Element>): ComponentName {
        bind(targetOf(written.kind, written.name), name)
        contents[name.key] = content
        return name
    }

    private fun bind(target: Target, name: ComponentName) {
        names[target] = name
        origins.getOrPut(name.key) { mutableListOf() }.add(target)
    }

    private fun merge(name: ComponentName) {
        val target = aliasedBy(contentOf(name))?.takeUnless { found -> found in names } ?: return
        val element = document.targets[target] ?: return
        bind(target, name)
        contents[name.key] = Referable.Inline(element)
    }

    private fun aliasedBy(content: Referable<Element>): Target? = when (content) {
        is Referable.Inline -> (content.value as? SchemaDefinition)?.let(::aliasedBy)
        is Referable.Referenced -> aliasedBy(content.reference)
    }

    private fun aliasedBy(reference: Reference): Target? {
        val isPlain = reference.summary == null && reference.description == null
        return reference.target.takeIf { isPlain }
    }

    private fun aliasedBy(schema: SchemaDefinition): Target? {
        val builder = SchemaDefinitionBuilder()
        builder.reference = schema.reference
        builder.adopt(schema.extensions)
        val isPlain = builder.build() == schema
        return schema.reference?.target.takeIf { isPlain }
    }

    private fun claimed(kind: ReferenceKind, text: String): ComponentName {
        val cleaned = text.map { character -> character.takeIf { ComponentRules.isName(it.toString()) } ?: REPLACEMENT }
        val stem = cleaned.joinToString("").ifEmpty { kind.name }
        val numbered = generateSequence(2) { number -> number + 1 }.map { number -> "$stem$REPLACEMENT$number" }
        val candidates = sequenceOf(stem) + numbered
        return candidates
            .map { name -> ComponentName(kind, name) }
            .first { name -> name.key !in contents }
    }

    private fun targetOf(kind: ReferenceKind, name: String): Target =
        Target(place, JsonPointer.of(Keys.COMPONENTS, kind.section, name))

    private fun contentsOf(kind: ReferenceKind): List<Pair<ComponentName, Referable<Element>>> {
        val components = document.components ?: return emptyList()
        val section = sectionOf(components, kind)
        return section.map { [name, content] -> ComponentName(kind, name) to content }
    }

    private fun sectionOf(components: Components, kind: ReferenceKind): Map<String, Referable<Element>> = when (kind) {
        ReferenceKind.Schema -> inline(components.schemas)
        ReferenceKind.Response -> components.responses
        ReferenceKind.Parameter -> components.parameters
        ReferenceKind.Example -> components.examples
        ReferenceKind.RequestBody -> components.requestBodies
        ReferenceKind.Header -> components.headers
        ReferenceKind.SecurityScheme -> components.securitySchemes
        ReferenceKind.Link -> components.links
        ReferenceKind.Callback -> components.callbacks
        ReferenceKind.PathItem -> inline(components.pathItems)
        ReferenceKind.MediaType -> components.mediaTypes
    }

    private fun inline(elements: Map<String, Element>): Map<String, Referable<Element>> =
        elements.mapValues { [_, element] -> Referable.Inline(element) }
}
