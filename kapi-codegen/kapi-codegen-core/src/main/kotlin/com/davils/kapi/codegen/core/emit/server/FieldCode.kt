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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.emit.ValidationCode
import com.davils.kapi.codegen.core.emit.client.SerializerCode
import com.davils.kapi.codegen.core.model.plan.LimitKind
import com.davils.kapi.codegen.core.model.plan.RulePlan
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.operation.plan.FieldKind
import com.davils.kapi.codegen.core.operation.plan.FieldPlan
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.joinToCode

private const val PARTS: String = "parts"

private const val INPUT: String = "input"

private const val JSON: String = "application/json"

private const val TEXT: String = "text/plain"

private const val LET: String = "%L?.let { part -> %L }"

private const val MAP: String = "%L?.map { part -> %L }"

internal class FieldCode(private val serializers: SerializerCode, private val validation: ValidationCode) {
    fun part(field: FieldPlan): CodeBlock {
        val named = CodeBlock.of("{ part -> part.name == %S }", field.wireName)
        val single = CodeBlock.of("%N?.firstOrNull %L", PARTS, named)
        val many = CodeBlock.of("%N?.filter %L", PARTS, named)
        val file = CodeBlock.of(
            "%T(part.content, part.filename, part.contentType?.toString())",
            ServerTypes.filePart,
        )
        val source = CodeBlock.of("%N, %S", PARTS, field.wireName)
        return when (field.kind) {
            FieldKind.File -> checked(field, CodeBlock.of(LET, single, file))
            FieldKind.Files -> checked(field, CodeBlock.of(present(field), CodeBlock.of(MAP, many, file)))
            FieldKind.Text -> decoded(function = "part", source = source, field = field, types = textTypesOf(field))
            FieldKind.Texts, FieldKind.Items -> items(field)
            FieldKind.Json -> decoded("part", source, field)
        }
    }

    private fun present(field: FieldPlan): String = "%L?.ifEmpty { null }".takeIf { isAbsentAllowed(field) } ?: "%L"

    private fun isAbsentAllowed(field: FieldPlan): Boolean {
        val limits = field.type.rules.filterIsInstance<RulePlan.Limit>()
        return field.type.isNullable && limits.any { rule -> rule.kind == LimitKind.MinItems && rule.value > 0 }
    }

    private fun given(field: FieldPlan): CodeBlock {
        val parts = CodeBlock.of("%N", PARTS)
        val name = field.wireName
        val given = CodeBlock.of("%N?.takeIf { found -> found.any { part -> part.name == %S } }", PARTS, name)
        return CodeBlock.of("%L, %S", given.takeIf { isAbsentAllowed(field) } ?: parts, name)
    }

    fun decoded(function: String, source: CodeBlock, field: FieldPlan, types: CodeBlock? = null): CodeBlock =
        CodeBlock.of(
            "%N.%L(%L, %L, %L, %L%L)",
            INPUT,
            function,
            source,
            serializer(field.type),
            !field.type.isNullable,
            types ?: ServerTypes.mediaType(mediaTypeOf(field)),
            rule(field.type, field.name),
        )

    fun checked(field: FieldPlan, value: CodeBlock): CodeBlock {
        val rule = validation.located(field.type.copy(isNullable = false), field.name)
        if (rule.isEmpty()) return value
        return CodeBlock.of("%N.checked(%S, %L) {\n⇥%L⇤}", INPUT, field.wireName, value, rule)
    }

    private fun items(field: FieldPlan): CodeBlock {
        val item = (field.type.shape as? TypeShape.Items)?.item ?: field.type
        val media = CodeBlock.of(", mediaType = %L", ServerTypes.mediaType(mediaTypeOf(field)))
        val texts = textTypesOf(field)?.let { types -> CodeBlock.of(", mediaTypes = %L", types) }
        return CodeBlock.of(
            "%N.partItems(%L, %L%L%L)",
            INPUT,
            given(field),
            serializer(item),
            media.takeIf { field.kind == FieldKind.Items } ?: texts ?: "",
            rule(field.type, field.name),
        )
    }

    fun rule(type: TypeUse, name: String): CodeBlock = rule(validation.value(type.copy(isNullable = false), name))

    fun rule(checks: CodeBlock): CodeBlock {
        if (checks.isEmpty()) return CodeBlock.of("")
        return CodeBlock.of(", rule = {\n⇥%L⇤}", checks)
    }

    private fun textTypesOf(field: FieldPlan): CodeBlock? {
        val declared = field.accepted.mapNotNull(MediaType::parseOrNull)
        val others = declared.filter { type -> type.essence != TEXT }
        val types = (listOf(TEXT) + others.map(MediaType::toString)).map(ServerTypes::mediaType)
        return CodeBlock.of("listOf(%L)", types.joinToCode(", ")).takeIf { others.isNotEmpty() }
    }

    private fun mediaTypeOf(field: FieldPlan): String {
        val declared = field.contentType ?: JSON
        return TEXT.takeIf { field.kind == FieldKind.Text } ?: declared
    }

    private fun serializer(type: TypeUse): CodeBlock = serializers.of(type.copy(isNullable = false))
}
