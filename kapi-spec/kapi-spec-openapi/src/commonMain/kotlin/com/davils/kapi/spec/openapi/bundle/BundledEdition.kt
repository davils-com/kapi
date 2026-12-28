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

import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.security.SecurityRequirement
import com.davils.kapi.spec.openapi.read.reference.ReferenceKind
import com.davils.kapi.spec.openapi.write.Edition
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import com.davils.kore.core.text.SafeText

private val webSchemes: List<String> = listOf("https://", "http://")

internal class BundledEdition(
    private val document: Document,
    private val catalogue: ComponentCatalogue,
    private val refuse: (message: String, location: Location?) -> Unit,
) : Edition {
    private val requested: OrderedSet<String> = OrderedSet()

    private val pending: ArrayDeque<ComponentName> = ArrayDeque()

    private var uses: OrderedSet<String> = OrderedSet()

    override val isComplete: Boolean = false

    fun next(): ComponentName? = pending.removeFirstOrNull()

    fun <T> tracked(write: () -> T): Pair<T, List<String>> {
        val own = OrderedSet<String>()
        uses = own
        return write() to own.toList()
    }

    fun use(name: ComponentName) {
        uses.add(name.key)
        if (requested.add(name.key)) pending.add(name)
    }

    override fun textOf(reference: Reference): String {
        val name = located(reference.target, reference.location)
        if (name != null) return name.reference
        refuse("The reference ${SafeText.quoted(reference.text)} leads to nothing", reference.location)
        return reference.text
    }

    override fun schemeOf(requirement: SecurityRequirement, key: String): String {
        val reference = requirement.references[key]
        val declared = catalogue.nameOf(ReferenceKind.SecurityScheme, key)
        declared?.let(::use)
        val name = declared ?: reference?.let { found -> located(found.target, found.location) }
        if (name != null) return name.name
        refuse("The security scheme ${SafeText.quoted(key)} is not declared", requirement.location)
        return key
    }

    override fun targetOf(schema: SchemaDefinition, text: String): String {
        val declared = catalogue.nameOf(ReferenceKind.Schema, text)
        declared?.let(::use)
        val name = declared ?: mappedBy(schema, text)?.let { target -> located(target, schema.location) }
        if (name != null) return name.reference
        refuse("The discriminator maps to ${SafeText.quoted(text)}, which is no schema", schema.location)
        return text
    }

    override fun dynamicOf(schema: SchemaDefinition, text: String): String {
        refuse("The schema holds the dynamic reference ${SafeText.quoted(text)}", schema.location)
        return text
    }

    override fun linkOf(url: String): String? =
        url.takeIf { webSchemes.any { scheme -> url.startsWith(scheme, ignoreCase = true) } }

    private fun located(target: Target, location: Location?): ComponentName? {
        val element = document.targets[target]
        val isInexpressible = element is PathItem && !document.version.family.isAtLeast(VersionFamily.V31)
        if (isInexpressible) refuse("OpenAPI 3.0 has no components for the path item a callback refers to", location)
        val name = catalogue.nameOf(target) ?: element?.let { found -> catalogue.hoisted(target, found) }
        name?.let(::use)
        return name
    }

    private fun mappedBy(schema: SchemaDefinition, text: String): Target? {
        val place = schema.location?.document ?: catalogue.place
        val self = document.self?.takeIf { place == catalogue.place }
        val base = self?.let { written -> UriResolution.selfOf(place, written) } ?: place
        val reference = UriResolution.parse(text) ?: return null
        val target = UriResolution.target(base, reference)
        return target?.let { found -> Target(place.takeIf { found.document == base } ?: found.document, found.pointer) }
    }
}
