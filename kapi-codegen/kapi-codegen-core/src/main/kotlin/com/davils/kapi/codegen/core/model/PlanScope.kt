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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.ModelCatalog
import com.davils.kapi.codegen.core.model.plan.ModelPlan
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.naming.NameClaim
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.codegen.core.pipeline.place
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

private const val SEPARATOR: Char = '/'

private const val COMPONENT_DEPTH: Int = 3

private val componentPath: List<String> = listOf("components", "schemas")

internal class PlanScope(
    val document: Document,
    val names: Map<String, String>,
    val findings: Findings,
    private val table: NameTable,
    private val catalogs: List<ModelCatalog>,
) {
    private val declared: MutableList<ModelPlan> = mutableListOf()

    private val byName: MutableMap<String, ModelPlan> = mutableMapOf()

    val schemas: Map<String, Schema> = document.components?.schemas.orEmpty()

    private val origins: MutableMap<String, Location> = mutableMapOf()

    private val inline: MutableMap<Location, String> = mutableMapOf()

    val plans: List<ModelPlan>
        get() {
            val unions = declared.filterIsInstance<ModelPlan.UnionPlan>()
            val pairs = unions.flatMap { union -> union.members.map { member -> member.type to union.name } }
            val owners = pairs.groupBy(keySelector = { [type, _] -> type }, valueTransform = { [_, union] -> union })
            return declared.map { plan -> linked(plan, owners) }.sortedBy(ModelPlan::name)
        }

    val documentUri: String get() = document.place.document.value

    val documentName: String get() = documentUri.substringAfterLast(SEPARATOR)

    fun component(key: String): Schema? = schemas[key]

    fun contentOf(content: Map<String, Referable<MediaType>>): Map<String, MediaType> =
        content.mapNotNull { [type, media] -> document.resolve(media)?.let { resolved -> type to resolved } }.toMap()

    fun foreign(reference: Reference): TypeShape.Named? = ModelCatalogs.foreign(catalogs, reference)

    fun componentOf(reference: Reference): Schema? = located(reference)?.second

    fun targetOf(reference: Reference): Schema? =
        componentOf(reference) ?: document.targets[reference.target] as? Schema

    fun auditReference(reference: Reference) {
        val [key, schema] = located(reference) ?: return
        if (!isIgnored(schema)) return
        findings.error(
            CodegenCodes.REFERENCE_UNSUPPORTED,
            "The schema ${shown(key)} is left out by ${Keywords.IGNORE}, but the document refers to it here",
            reference.location,
        )
    }

    fun isIgnored(schema: Schema): Boolean = SchemaMarkers(this).isIgnored(schema)

    fun keyOf(reference: Reference): String? = located(reference)?.first

    fun mappedKey(definition: Schema, text: String): String? {
        if (text in schemas) return text
        val place = definition.place.document
        val base = document.self
            ?.takeIf { place == document.place.document }
            ?.let { self -> UriResolution.selfOf(place, self) }
            ?: place
        val target = UriResolution.parse(text)?.let { reference -> UriResolution.target(base, reference) }
        val own = target?.takeIf { found -> found.document == base }
        return own?.let { found -> located(Target(place, found.pointer)) }?.first
    }

    fun located(reference: Reference): Pair<String, Schema>? = located(reference.target)

    private fun located(target: Target): Pair<String, Schema>? {
        val tokens = target.pointer.tokens
        val isComponent = tokens.size == COMPONENT_DEPTH && tokens.take(2) == componentPath
        val isLocal = target.document == document.place.document
        if (!isComponent || !isLocal) return null
        return schemas[tokens.last()]?.let { schema -> tokens.last() to schema }
    }

    fun plannedName(schema: Schema): String? = inline[schema.place]

    fun remember(schema: Schema, name: String) {
        inline[schema.place] = name
    }

    fun planOf(name: String): ModelPlan? = byName[name]

    fun declare(plan: ModelPlan) {
        declared += plan
        val _ = byName.putIfAbsent(plan.name, plan)
    }

    fun claim(name: String, schema: Schema) {
        val origin = "The schema ${shown(originOf(schema))}"
        table.claim(NameClaim(name = name, origin = origin, location = schema.location))
    }

    fun claimName(name: String, origin: String, location: Location? = null) {
        table.claim(NameClaim(name, origin, location))
    }

    fun originOf(schema: Schema): String {
        val location = schema.place
        val origin = location.document.value.substringAfterLast(SEPARATOR) + "#" + location.pointer
        origins[origin] = location
        return origin
    }

    fun locationOf(origin: String): Location? = origins[origin]

    private fun linked(plan: ModelPlan, owners: Map<String, List<String>>): ModelPlan {
        val objectPlan = plan as? ModelPlan.ObjectPlan ?: return plan
        val unions = owners[plan.name].orEmpty().toSortedSet()
        return objectPlan.copy(unions = unions.toList())
    }

    fun unchecked(schema: Schema, keyword: String) {
        findings.warn(
            CodegenCodes.SCHEMA_UNCHECKED,
            "The generated validate() does not check $keyword",
            schema.location,
        )
    }

    fun omitted(schema: Schema, what: String) {
        findings.warn(CodegenCodes.SCHEMA_OMITTED, "The generated classes leave out $what", schema.location)
    }

    fun unsupported(schema: Schema, what: String) {
        findings.error(
            CodegenCodes.SCHEMA_UNSUPPORTED,
            "The generator has no Kotlin for $what yet",
            schema.location,
        )
    }
}
