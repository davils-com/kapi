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
import com.davils.kapi.codegen.core.model.ModelPlanner
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

private const val DATA: String = "data"

private const val RETRY: String = "retry"

private val texts: Set<String> = setOf(DATA, "event", "id")

internal class EventPlanner(private val scope: PlanScope, private val models: ModelPlanner) {
    private val types: ParameterTypes = ParameterTypes(scope)

    fun audit(schema: Schema, context: String) {
        audit(schema, context, emptyList())
    }

    private fun audit(schema: Schema, context: String, passed: List<Schema>) {
        val definition = schema as? SchemaDefinition
        val shape = models.shapeOf(schema)
        val choice = definition?.takeIf { shape == null }
        val nested = choice?.let(::nestedOf).orEmpty()
        val next = nested.filterNot { found -> passed.any { seen -> seen === found } }
        next.forEach { found -> audit(found, context, passed + found) }
        if (nested.isNotEmpty()) return
        val properties = shape?.properties.orEmpty()
        if (DATA !in properties) return refuseWhole(schema.location)
        properties.forEach { [name, property] -> field(name, property, context) }
    }

    private fun nestedOf(definition: SchemaDefinition): List<Schema> {
        val target = definition.reference?.let(scope::componentOf)
        return listOfNotNull(target) + definition.oneOf + definition.anyOf
    }

    private fun field(name: String, property: Schema, context: String) {
        val isKnown = name in texts || name == RETRY
        val unknown = "the property ${shown(name)} of a server-sent event, which has no such field"
        if (!isKnown) return refuse(unknown, property)
        val shape = models.typeOf(property, context + Identifiers.type(name)).shape
        val isExpected = isText(shape).takeIf { name in texts } ?: isInteger(shape)
        val type = "string".takeIf { name in texts } ?: "integer"
        if (isExpected) return
        refuse("the field ${shown(name)} of a server-sent event unless it has the type $type", property)
    }

    private fun isText(shape: TypeShape): Boolean {
        val isBytes = (shape as? TypeShape.Scalar)?.kind == ScalarKind.Bytes
        return isBytes || (types.isText(shape) && types.isQuoted(shape))
    }

    private fun isInteger(shape: TypeShape): Boolean {
        val kind = (shape as? TypeShape.Scalar)?.kind
        return shape is TypeShape.External || kind?.isIntegral == true
    }

    private fun refuse(what: String, schema: Schema) {
        val message = "The generator has no Kotlin for $what"
        scope.findings.error(CodegenCodes.OPERATION_UNSUPPORTED, message, schema.location)
    }

    private fun refuseWhole(location: Location?) {
        scope.findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The itemSchema of a stream of server-sent events describes the whole event and needs the property " +
                "$DATA; the keyword schema describes the content of $DATA alone",
            location,
        )
    }
}
