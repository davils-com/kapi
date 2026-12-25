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

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.model.ModelPlanner
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.model.plan.isMasked
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.naming.NameClaim
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.operation.plan.HeaderPlan
import com.davils.kapi.codegen.core.pipeline.isTrue
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.content.Response
import com.davils.kapi.spec.openapi.model.parameter.Header
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.resolve

private const val CONTENT_TYPE: String = "content-type"

private const val SUFFIX: String = "Header"

private val taken: Set<String> = setOf("body", "content", "headers", "status", "exchange", "decoding", "client")

private val readers: Map<ScalarKind, String> = mapOf(
    ScalarKind.Text to HeaderPlan.TEXT,
    ScalarKind.Int to "int",
    ScalarKind.Long to "long",
    ScalarKind.Double to "double",
    ScalarKind.Float to "float",
    ScalarKind.Flag to "flag",
)

private val text: TypeUse = TypeUse(TypeShape.Scalar(ScalarKind.Text))

internal class HeaderPlanner(private val scope: PlanScope, private val models: ModelPlanner) {
    fun plan(context: String, response: Response, reserved: Set<String>): Headers {
        val names = NameTable(scope.findings)
        val sorted = response.headers.entries.sortedBy { [name, _] -> name.lowercase() }
        val declared = sorted.filterNot { [name, _] -> name.lowercase() == CONTENT_TYPE }
        val plans = declared.flatMap { [name, referable] ->
            val resolved = listOfNotNull(scope.document.resolve(referable))
            resolved.map { header -> plan(context, name to header, taken + reserved) }
        }
        val [typed, texts] = plans.partition { header -> header.declared == null }
        typed.forEach { [name, wireName] ->
            val origin = "The header ${shown(wireName)}"
            names.claim(NameClaim(name = name, origin = origin, location = response.location))
        }
        return Headers(typed = typed, texts = texts.sortedBy { header -> header.type.isNullable })
    }

    private fun plan(context: String, entry: Pair<String, Header>, reserved: Set<String>): HeaderPlan {
        val [wireName, header] = entry
        val member = Identifiers.member(wireName)
        val name = (member + SUFFIX).takeIf { member in reserved } ?: member
        val isSensitive = header.extensions.flag(Keywords.SENSITIVE).isTrue()
        val use = header.schema?.let { schema -> models.typeOf(schema, context + Identifiers.type(name)) }
        val reader = use?.let(::readerOf).takeUnless { isSensitive }
        if (use == null || reader == null) return text(name, entry, use)
        return HeaderPlan(
            name = name,
            wireName = wireName,
            type = TypeUse(
                shape = use.shape,
                isNullable = use.isNullable || !header.isRequired,
                isSensitive = use.isMasked(),
            ),
            reader = reader,
        )
    }

    private fun text(name: String, entry: Pair<String, Header>, use: TypeUse?): HeaderPlan {
        val [wireName, header] = entry
        val isSensitive = header.extensions.flag(Keywords.SENSITIVE).isTrue()
        return HeaderPlan(
            name = name,
            wireName = wireName,
            type = text.copy(
                isNullable = use?.isNullable == true || !header.isRequired,
                isSensitive = isSensitive || use?.isMasked() == true,
                hints = firstOf(header.schema),
            ),
            reader = HeaderPlan.TEXT,
            declared = use ?: text,
        )
    }

    private fun firstOf(schema: Schema?): List<Value> {
        val definition = schema as? SchemaDefinition
        val target = definition?.reference?.let(scope::targetOf) as? SchemaDefinition
        val values = (target ?: definition)?.enumeration.orEmpty()
        return values.filterNot { value -> value is Value.Null }.take(1)
    }

    private fun readerOf(use: TypeUse): String? {
        val scalar = use.shape as? TypeShape.Scalar ?: return null
        return readers[scalar.kind]
    }

    data class Headers(val typed: List<HeaderPlan>, val texts: List<HeaderPlan>)
}
