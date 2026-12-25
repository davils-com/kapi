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

import com.davils.kapi.codegen.core.ModelKind
import com.davils.kapi.codegen.core.emit.Kotlin
import com.davils.kapi.codegen.core.emit.Texts
import com.davils.kapi.codegen.core.emit.ValidationCode
import com.davils.kapi.codegen.core.emit.client.SerializerCode
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.operation.plan.BodyKind
import com.davils.kapi.codegen.core.operation.plan.BodyPlan
import com.davils.kapi.codegen.core.operation.plan.FieldDependency
import com.davils.kapi.codegen.core.operation.plan.FieldKind
import com.davils.kapi.codegen.core.operation.plan.FieldPlan
import com.davils.kapi.codegen.core.operation.plan.OperationPlan
import com.davils.kapi.codegen.core.operation.plan.ParameterPlace
import com.davils.kapi.codegen.core.operation.plan.ParameterPlan
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.joinToCode

private const val BODY: String = "body"

private const val FORM: String = "form"

private const val PARTS: String = "parts"

private const val INPUT: String = "input"

private const val FORM_TYPE: String = "application/x-www-form-urlencoded"

private const val ABSENT: String = "%N == null"

private const val DECLARED: String = "val %N = %L\n"

internal class InputCode(
    private val serializers: SerializerCode,
    private val fields: Map<String, List<String>>,
    private val validation: ValidationCode,
) {
    private val reads: FieldCode = FieldCode(serializers, validation)

    fun of(operation: OperationPlan, form: ClassName): Reading {
        val code = CodeBlock.builder()
        val checks = mutableListOf(CodeBlock.of("!%N.isValid", INPUT))
        val arguments = mutableListOf<Pair<String, CodeBlock>>()
        code.add("val %N = request.input()\n", INPUT)
        operation.parameters.forEach { parameter ->
            code.add(DECLARED, parameter.name, read(parameter))
            if (!parameter.type.isNullable) checks += CodeBlock.of(ABSENT, parameter.name)
            arguments += parameter.name to CodeBlock.of("%N", parameter.name)
        }
        val body = operation.body
        if (body != null) {
            val [decoding, refusals, passed] = body(body, form)
            code.add(decoding)
            checks += refusals
            arguments += passed
        }
        code.add("if (%L) return %N.refused()\n", checks.joinToCode(" || "), INPUT)
        return Reading(code.build(), emptyList(), arguments)
    }

    private fun body(body: BodyPlan, form: ClassName): Reading = when (body.kind) {
        BodyKind.Json, BodyKind.Xml -> {
            whole(
                body,
                CodeBlock.of(
                    "%N.body(%L, %L, %L%L)",
                    INPUT,
                    serializer(body.type),
                    required(body),
                    ranges(body),
                    reads.rule(validation.located(body.type.copy(isNullable = false), BODY)),
                ),
            )
        }

        BodyKind.Binary -> {
            NamedMedia.of(
                body,
                whole(body, CodeBlock.of("%N.bytes(%L, %L%L)", INPUT, required(body), ranges(body), content(body))),
            )
        }

        BodyKind.Upload -> {
            whole(body, CodeBlock.of("%N.upload(%L, %L)", INPUT, required(body), ranges(body)))
        }

        BodyKind.Form -> {
            form(body, form)
        }

        BodyKind.Multipart -> {
            multipart(body)
        }
    }

    private fun content(body: BodyPlan): CodeBlock {
        val content = body.content ?: return CodeBlock.of("")
        val isText = (content.shape as? TypeShape.Scalar)?.kind == ScalarKind.Text
        val text = content.takeIf { isText }?.let { use -> validation.text(use, BODY) }
        return reads.rule(text ?: validation.located(content, BODY))
    }

    private fun whole(body: BodyPlan, read: CodeBlock): Reading {
        val code = CodeBlock.of(DECLARED, BODY, read)
        val checks = listOf(CodeBlock.of(ABSENT, BODY)).filter { !body.type.isNullable }
        return Reading(code, checks, listOf(BODY to CodeBlock.of("%N", BODY)))
    }

    private fun form(body: BodyPlan, form: ClassName): Reading {
        val read = CodeBlock.of(
            "%N.body(%T.serializer(), %L, %L)",
            INPUT,
            form,
            isRequired(body),
            ServerTypes.ranges(FORM_TYPE),
        )
        val code = CodeBlock.builder()
        code.add(DECLARED, FORM, read)
        val checks = mutableListOf<CodeBlock>()
        if (isRequired(body)) checks += CodeBlock.of(ABSENT, FORM)
        val values = mutableMapOf<String, CodeBlock>()
        val arguments = body.fields.map { field ->
            val value = CodeBlock.of("%N?.%N", FORM, field.name)
            val read = reads.decoded("field", CodeBlock.of("%S, %L", field.wireName, value), field)
            val reading = read.takeIf { isDecoded(field) } ?: reads.checked(field, value)
            if (reading != value) {
                code.add(DECLARED, field.name, reading)
                checks += required(field)
            }
            val direct = CodeBlock.of("%N.%N", FORM, field.name).takeIf { reading == value && isRequired(body) }
            values[field.name] = value.takeIf { reading == value } ?: CodeBlock.of("%N", field.name)
            field.name to (direct ?: values.getValue(field.name))
        }
        body.dependencies.forEach { dependency -> code.add(dependent(dependency, values)) }
        return Reading(code.build(), checks, arguments)
    }

    private fun multipart(body: BodyPlan): Reading {
        val code = CodeBlock.builder()
        val rule = body.known?.let(::closed) ?: CodeBlock.of("")
        code.add("val %N = %N.parts(%L%L)\n", PARTS, INPUT, isRequired(body), rule)
        val checks = mutableListOf<CodeBlock>()
        val arguments = body.fields.map { field ->
            code.add(DECLARED, field.name, reads.part(field))
            checks += required(field)
            field.name to CodeBlock.of("%N", field.name)
        }
        body.dependencies.forEach { dependency -> code.add(dependent(dependency, arguments.toMap())) }
        return Reading(code.build(), checks, arguments)
    }

    private fun closed(known: Set<String>): CodeBlock {
        val names = known.map { name -> Texts.exact(name) }.joinToCode(", ")
        return reads.rule(
            CodeBlock.of(
                "%M(it.mapNotNull { part -> part.name } - setOf(%L))\n",
                Kotlin.unknownProperties,
                names,
            ),
        )
    }

    private fun dependent(dependency: FieldDependency, values: Map<String, CodeBlock>): CodeBlock {
        val [trigger, dependent] = dependency
        return CodeBlock.of(
            "%N.checked(%S, %L) {·if·(%L·==·null)·fail(%L, %T.DEPENDENT_REQUIRED)·}\n",
            INPUT,
            dependent.wireName,
            values.getValue(trigger.name),
            values.getValue(dependent.name),
            Texts.exact("is required when ${trigger.wireName} is given"),
            Kotlin.codes,
        )
    }

    private fun required(field: FieldPlan): List<CodeBlock> =
        listOf(CodeBlock.of(ABSENT, field.name)).filter { !field.type.isNullable }

    private fun isRequired(body: BodyPlan): Boolean =
        !body.type.isNullable || body.fields.any { field -> !field.type.isNullable }

    private fun required(body: BodyPlan): Boolean = !body.type.isNullable

    private fun ranges(body: BodyPlan): CodeBlock = ServerTypes.ranges(body.range ?: body.contentType)

    private fun serializer(type: TypeUse): CodeBlock = serializers.of(type.copy(isNullable = false))

    private fun read(parameter: ParameterPlan): CodeBlock {
        val shape = parameter.type.shape
        val items = (shape as? TypeShape.Items)?.let { found -> read("items", parameter, found.item) }
        val whole = queryString(parameter).takeIf { parameter.placement == ParameterPlace.QueryString }
        val fields = objectOf(parameter).takeIf { isObject(shape) }
        return whole ?: fields ?: items ?: read("value", parameter, parameter.type)
    }

    private fun queryString(parameter: ParameterPlan): CodeBlock = CodeBlock.of(
        "%N.queryString(%L, %L, %L%L)",
        INPUT,
        ServerTypes.mediaType(parameter.mediaType ?: FORM_TYPE),
        serializer(parameter.type),
        !parameter.type.isNullable,
        reads.rule(parameter.type, parameter.name),
    )

    private fun objectOf(parameter: ParameterPlan): CodeBlock {
        val named = parameter.type.shape as? TypeShape.Named
        val names = named?.let { found -> fields[found.name] }.orEmpty()
        val set = names.map { name -> Texts.exact(name) }.joinToCode(", ")
        return CodeBlock.of(
            "%N.fields(%T.%L, %L, %L, %L, setOf(%L)%L)",
            INPUT,
            ServerTypes.place,
            parameter.placement.name,
            format(parameter),
            serializer(parameter.type),
            !parameter.type.isNullable,
            set,
            reads.rule(parameter.type, parameter.name),
        )
    }

    private fun read(function: String, parameter: ParameterPlan, single: TypeUse): CodeBlock = CodeBlock.of(
        "%N.%L(%T.%L, %L, %T(%L, %L), %L%L)",
        INPUT,
        function,
        ServerTypes.place,
        parameter.placement.name,
        format(parameter),
        ServerTypes.text,
        serializer(single),
        parameter.isQuoted,
        !parameter.type.isNullable,
        reads.rule(parameter.type, parameter.name),
    )

    private fun format(parameter: ParameterPlan): CodeBlock {
        val reserved = CodeBlock.of(", isReservedAllowed = true").takeIf { parameter.isReservedAllowed }
        return CodeBlock.of(
            "%T(%S, %T.%L, %L%L)",
            ServerTypes.format,
            parameter.wireName,
            ServerTypes.style,
            parameter.style,
            parameter.isExploded,
            reserved ?: "",
        )
    }

    data class Reading(
        val code: CodeBlock,
        val checks: List<CodeBlock>,
        val arguments: List<Pair<String, CodeBlock>>,
    )

    companion object {
        fun isDecoded(field: FieldPlan): Boolean {
            if (field.kind == FieldKind.Json) return true
            val isString = (field.type.shape as? TypeShape.Scalar)?.kind == ScalarKind.Text
            return field.kind == FieldKind.Text && (!isString || field.type.rules.isNotEmpty())
        }

        fun isObject(shape: TypeShape): Boolean =
            shape is TypeShape.Entries || (shape as? TypeShape.Named)?.kind == ModelKind.Object
    }
}
