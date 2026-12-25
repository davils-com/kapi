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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.model.ModelPlanner
import com.davils.kapi.codegen.core.model.ObjectShape
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.model.SchemaMarkers
import com.davils.kapi.codegen.core.model.plan.FileShapes
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.operation.plan.BodyKind
import com.davils.kapi.codegen.core.operation.plan.FieldDependency
import com.davils.kapi.codegen.core.operation.plan.FieldKind
import com.davils.kapi.codegen.core.operation.plan.FieldPlan
import com.davils.kapi.codegen.core.operation.plan.FormPlan
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.codegen.core.pipeline.valueOrNull
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.schema.Schema

private const val JSON: String = "application/json"

private val files: Set<FieldKind> = setOf(FieldKind.File, FieldKind.Files)

private val structured: Set<FieldKind> = setOf(FieldKind.Json, FieldKind.Items)

internal class FieldPlanner(private val scope: PlanScope, private val models: ModelPlanner) {
    private val types: ParameterTypes = ParameterTypes(scope)

    private val markers: SchemaMarkers = SchemaMarkers(scope)

    private val names: ClientNames = ClientNames(scope.findings)

    private val kinds: List<Pair<(TypeShape) -> Boolean, FieldKind>> = listOf(
        ::isFile to FieldKind.File,
        ::isFiles to FieldKind.Files,
        types::isText to FieldKind.Text,
        types::isTexts to FieldKind.Texts,
    )

    fun plan(context: String, media: MediaType, body: BodyKind): FormPlan {
        val schema = media.schema
        val shape = schema?.let(models::shapeOf) ?: ObjectShape(emptyMap(), emptySet())
        val written = shape.properties.filterValues { property -> !markers.isReadOnly(property) }
        val properties = written.filterValues { property -> !markers.isIgnored(property) }
        if (properties.isEmpty()) refuse("a form that is no object with properties", media.location)
        schema?.let { found -> models.undeclared(found, shape) }
        val fields = properties.map { [name, property] ->
            val site = FieldSite(
                wireName = name,
                schema = property,
                isRequired = name in shape.required,
                encoding = media.encoding[name],
                body = body,
            )
            field(context, site)
        }
        return FormPlan(fields = fields, known = shape.known, dependencies = dependencies(schema, shape, fields))
    }

    private fun dependencies(schema: Schema?, shape: ObjectShape, fields: List<FieldPlan>): List<FieldDependency> {
        val byName = fields.associateBy(FieldPlan::wireName)
        val pairs = shape.dependencies.flatMap { [trigger, names] -> names.map { name -> trigger to name } }
        val known = pairs.filter { [trigger, name] -> trigger in byName && name in byName }
        if (known.size < pairs.size && schema != null) scope.unchecked(schema, "dependentRequired")
        val found = known.map { [trigger, name] ->
            FieldDependency(trigger = byName.getValue(trigger), dependent = byName.getValue(name))
        }
        return found.filter { dependency -> dependency.dependent.type.isNullable }
    }

    private fun field(context: String, site: FieldSite): FieldPlan {
        val name = nameOf(site)
        val use = models.typeOf(site.schema, context + Identifiers.type(name))
        val kind = kindOf(use.shape, site.body)
        names.audit(name, "The field ${shown(site.wireName)}", site.schema.location)
        audit(site, kind)
        val declared = fileOf(use).takeIf { kind in files } ?: use
        return FieldPlan(
            name = name,
            wireName = site.wireName,
            type = declared.copy(isNullable = use.isNullable || !site.isRequired),
            kind = kind,
            contentType = contentTypeOf(site, kind),
            accepted = MediaTypes.listed(site.encoding?.contentType.orEmpty()),
        )
    }

    private fun kindOf(shape: TypeShape, body: BodyKind): FieldKind {
        val matching = kinds.filter { [matches, _] -> matches(shape) }
        val isRepeated = shape is TypeShape.Items && body == BodyKind.Multipart
        val other = FieldKind.Items.takeIf { isRepeated } ?: FieldKind.Json
        return matching.map { [_, found] -> found }.firstOrNull() ?: other
    }

    private fun contentTypeOf(site: FieldSite, kind: FieldKind): String? {
        val declared = site.encoding?.contentType ?: return null
        val chosen = chosenOf(MediaTypes.listed(declared), kind)
        val isNamed = chosen != null || kind !in structured
        val isRead = MediaTypes.listed(declared).all { type -> MediaRange.parseOrNull(type) != null }
        if (!isNamed || !isRead) {
            val what = "the content type ${shown(declared)} of the field ${shown(site.wireName)}"
            refuse(what, site.encoding.location)
        }
        return chosen
    }

    private fun chosenOf(listed: List<String>, kind: FieldKind): String? {
        val [ranges, types] = listed.partition(MediaTypes::isRange)
        val isJson = ranges.any { range -> MediaTypes.holds(range, JSON) }
        val json = types.firstOrNull(MediaTypes::isJson) ?: JSON.takeIf { isJson }
        return json.takeIf { kind in structured } ?: types.firstOrNull()
    }

    private fun nameOf(site: FieldSite): String {
        val extensions = site.schema.extensions
        val declared = extensions.text(Keywords.NAME).valueOrNull()
        return declared ?: Identifiers.member(site.wireName)
    }

    private fun audit(site: FieldSite, kind: FieldKind) {
        val isFile = kind in files
        val isFormFile = isFile && site.body == BodyKind.Form
        if (isFormFile) refuse("the file ${shown(site.wireName)} in a form", site.schema.location)
        val encoding = site.encoding ?: return
        val isPlain = encoding.style == null && encoding.isExploded == null && encoding.headers.isEmpty()
        if (isPlain && !encoding.isReservedAllowed) return
        refuse("the encoding of the field ${shown(site.wireName)} beyond its content type", encoding.location)
    }

    private fun fileOf(use: TypeUse): TypeUse {
        val items = use.shape as? TypeShape.Items ?: return use.copy(shape = FileShapes.single)
        return use.copy(shape = TypeShape.Items(items.item.copy(shape = FileShapes.single)))
    }

    private fun isFile(shape: TypeShape): Boolean = (shape as? TypeShape.Scalar)?.kind == ScalarKind.Bytes

    private fun isFiles(shape: TypeShape): Boolean = shape is TypeShape.Items && isFile(shape.item.shape)

    private fun refuse(what: String, location: Location?) {
        scope.findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The generator has no Kotlin for $what yet",
            location,
        )
    }
}
