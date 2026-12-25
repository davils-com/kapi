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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.model.plan.RulePlan
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.SchemaType

private const val DEEPEST: Int = 128

private const val TYPE: String = "type"

private const val SERIALIZER: String = "serializer"

private const val REFERENCE: String = $$"$ref"

private const val PROPERTIES: String = "properties"

private const val CONSTANT: String = "const"

private const val ALL: String = "allOf"

private val json: TypeUse = TypeUse(TypeShape.Scalar(ScalarKind.Json))

private val formats: Map<SchemaType, Map<String, ScalarKind>> = mapOf(
    SchemaType.String to mapOf(
        "" to ScalarKind.Text,
        "date-time" to ScalarKind.Instant,
        "byte" to ScalarKind.Bytes,
        "binary" to ScalarKind.Bytes,
    ),
    SchemaType.Integer to mapOf(
        "" to ScalarKind.Long,
        "int32" to ScalarKind.Int,
        "uint64" to ScalarKind.UnsignedLong,
    ),
    SchemaType.Number to mapOf("" to ScalarKind.Double, "float" to ScalarKind.Float),
    SchemaType.Boolean to mapOf("" to ScalarKind.Flag),
)

internal class SchemaTypes(private val scope: PlanScope, private val planner: ModelPlanner) {
    private val references: SchemaReferences = SchemaReferences(scope, this)

    private val constants: SchemaConstants = SchemaConstants(scope)

    private val patterns: SchemaPatterns = SchemaPatterns(scope)

    private val markers: SchemaMarkers = SchemaMarkers(scope)

    private var depth: Int = 0

    fun typeOf(schema: Schema, context: String): TypeUse {
        if (depth >= DEEPEST) return tooDeep(schema)
        depth += 1
        val use = when (schema) {
            is FixedSchema -> fixed(schema)
            is SchemaDefinition -> defined(schema, context)
        }
        depth -= 1
        return use
    }

    private fun tooDeep(schema: Schema): TypeUse {
        scope.unsupported(schema, "types nested more than $DEEPEST deep")
        return json
    }

    fun componentOf(key: String, schema: Schema): TypeUse = references.component(key, schema)

    private fun fixed(schema: FixedSchema): TypeUse {
        if (!schema.isAccepting) scope.unsupported(schema, "a schema that accepts nothing")
        return json
    }

    private fun defined(definition: SchemaDefinition, context: String): TypeUse {
        SchemaSupport.audit(scope, definition)
        val use = external(definition)
            ?: referenced(definition)
            ?: optional(definition, context)
            ?: alias(definition, context)
            ?: model(definition, context)
            ?: typed(definition, context)
        return use.copy(
            isNullable = use.isNullable || SchemaKinds.isNullable(definition),
            isSensitive = markers.isSensitive(definition),
        )
    }

    private fun external(definition: SchemaDefinition): TypeUse? {
        val value = definition.extensions[Keywords.TYPE]
        val entries = (value as? Value.Mapping)?.entries.orEmpty()
        val type = textOf(value) ?: textOf(entries[TYPE]) ?: return null
        SchemaSupport.report(scope, definition, checked = SchemaKeywords.shapes - "enum")
        return TypeUse(TypeShape.External(type = type, serializer = textOf(entries[SERIALIZER])))
    }

    private fun referenced(definition: SchemaDefinition): TypeUse? {
        val use = references.referenced(definition)
        return use?.let { target -> narrowed(target, definition, checked = setOf(REFERENCE, PROPERTIES)) }
    }

    private fun optional(definition: SchemaDefinition, context: String): TypeUse? {
        val alternative = SchemaKinds.optionalOf(definition) ?: return null
        val use = typeOf(alternative, context).copy(isNullable = true)
        val keyword = SchemaKinds.choiceOf(definition)
        val beside = SchemaKeywords.of(definition).intersect(SchemaKeywords.objects)
        beside.forEach { found -> scope.unsupported(definition, "$found next to $keyword") }
        return narrowed(use, definition, checked = SchemaKeywords.objects + SchemaKeywords.choices)
    }

    private fun alias(definition: SchemaDefinition, context: String): TypeUse? {
        val base = SchemaKinds.aliasOf(definition) ?: return null
        val members = definition.allOf.filterIsInstance<SchemaDefinition>().filterNot { member -> member === base }
        val whole = narrowed(typeOf(base, context), definition, checked = setOf(ALL))
        return members.fold(whole) { use, member -> narrowed(use, member, checked = emptySet()) }
    }

    private fun narrowed(use: TypeUse, definition: SchemaDefinition, checked: Set<String>): TypeUse {
        val rules = rulesOf(definition, use.shape)
        SchemaSupport.report(scope, definition, checked + rules.map(RulePlan::keyword))
        formatted(definition, use.shape)
        return use.copy(rules = use.rules + rules)
    }

    private fun formatted(definition: SchemaDefinition, shape: TypeShape) {
        if (shape is TypeShape.External) return
        val kind = (shape as? TypeShape.Scalar)?.kind
        val format = SchemaFormats.unchecked(definition.format, kind)
        format?.let { what -> scope.unchecked(definition, what) }
    }

    private fun rulesOf(definition: SchemaDefinition, shape: TypeShape): List<RulePlan> = when (shape) {
        is TypeShape.Scalar -> scalarRules(definition, shape.kind)
        is TypeShape.Items -> SchemaRules.items(definition)
        is TypeShape.Entries -> SchemaRules.entries(definition)
        is TypeShape.Named, is TypeShape.External -> emptyList()
    }

    private fun scalarRules(definition: SchemaDefinition, kind: ScalarKind): List<RulePlan> {
        if (kind == ScalarKind.Json) return emptyList()
        val declared = SchemaRules.scalar(definition, kind)
        val bounds = SchemaFormats.bounds(format = definition.format, kind = kind, declared = declared)
        val rules = patterns.shared(declared + bounds + constants.rules(definition, kind))
        NumberLimits.beyond(rules).forEach { what -> scope.unsupported(definition, what) }
        patterns.audit(definition, rules)
        return rules
    }

    private fun model(definition: SchemaDefinition, context: String): TypeUse? {
        val kind = SchemaKinds.kindOf(definition) ?: return null
        val name = scope.plannedName(definition) ?: planned(definition, context)
        return TypeUse(TypeShape.Named(name, kind))
    }

    private fun planned(definition: SchemaDefinition, context: String): String {
        scope.remember(definition, context)
        scope.claim(context, definition)
        planner.declare(context, definition)
        return context
    }

    private fun typed(definition: SchemaDefinition, context: String): TypeUse {
        val type = SchemaSupport.typesOf(definition).firstOrNull()
        val constant = constants.kindOf(definition).takeIf { type == null }
        val scalars = formats[type] ?: constant?.let { kind -> mapOf("" to kind) }
        if (scalars != null) return scalar(definition, scalars)
        constants.refuseStructured(definition)
        return structured(definition, context, type)
    }

    private fun scalar(definition: SchemaDefinition, scalars: Map<String, ScalarKind>): TypeUse {
        val kind = scalars[definition.format.orEmpty()] ?: scalars.getValue("")
        val hints = definition.examples + listOfNotNull(definition.default)
        val use = TypeUse(TypeShape.Scalar(kind), hints = hints)
        return narrowed(use, definition, checked = emptySet())
    }

    private fun structured(definition: SchemaDefinition, context: String, type: SchemaType?): TypeUse {
        if (type == SchemaType.Array) {
            val items = TypeShape.Items(nested(definition.items, context + "Item"))
            return narrowed(TypeUse(items), definition, checked = setOf("items", CONSTANT))
        }
        val isMap = type == SchemaType.Object || definition.additionalProperties != null
        val entries = TypeShape.Entries(nested(definition.additionalProperties, context + "Value"))
        val shape = entries.takeIf { isMap } ?: json.shape
        return narrowed(TypeUse(shape), definition, checked = setOf("additionalProperties", CONSTANT))
    }

    private fun nested(schema: Schema?, context: String): TypeUse {
        if (schema == null) return json
        return typeOf(schema, context)
    }

    private fun textOf(value: Value?): String? = (value as? Value.Text)?.value
}
