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

package com.davils.kapi.codegen.core.emit.tool

import com.davils.kapi.codegen.core.emit.TextParts
import com.davils.kapi.codegen.core.emit.Texts
import com.davils.kapi.codegen.core.emit.client.CallTraits
import com.davils.kapi.codegen.core.emit.client.ClientTypes
import com.davils.kapi.codegen.core.tool.plan.ToolBody
import com.davils.kapi.codegen.core.tool.plan.ToolCall
import com.davils.kapi.codegen.core.tool.plan.ToolParameter
import com.davils.kapi.codegen.core.tool.plan.ToolPlan
import com.davils.kapi.codegen.core.tool.plan.ToolSchema
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.joinToCode

internal object ToolCode {
    fun of(plan: ToolPlan): CodeBlock {
        val code = CodeBlock.builder()
        code.add(request(plan.call))
        code.add("tool(%L, %L, request) {\n⇥", Texts.exact(plan.name), Texts.exact(plan.call.path))
        code.add(texts(plan))
        if (plan.uri == null) code.add(effects(plan))
        plan.parameters.forEach { [name, parameter] -> code.add(argument(name, parameter)) }
        plan.fixed.forEach { [name, value] -> code.add("fixed(%L, %L)\n", Texts.exact(name), Texts.exact(value)) }
        plan.body?.let { body -> code.add(body(body)) }
        if (plan.uri == null) code.add(schemas(plan))
        code.add("⇤}\n")
        return code.build()
    }

    private fun request(call: ToolCall): CodeBlock {
        val traits = CodeBlock.builder()
        traits.add(CallTraits.delivery(call.delivery))
        traits.add(CallTraits.accepted(call.accept))
        traits.add(CallTraits.security(call.security))
        traits.add(CallTraits.criticality(call.criticality))
        val start = CodeBlock.of("val request = %M(%S, %S)", ClientTypes.apiCall, call.operation, call.method)
        val block = CodeBlock.of(" {\n⇥%L⇤}", traits.build()).takeIf { traits.isNotEmpty() }
        return CodeBlock.of("%L%L\n", start, block ?: "")
    }

    private fun texts(plan: ToolPlan): CodeBlock {
        val texts = listOf(
            "title" to plan.title,
            "description" to plan.description,
            "uri" to plan.uri,
            "mediaType" to plan.answer.mediaType.takeIf { plan.uri != null },
        )
        val code = CodeBlock.builder()
        texts.forEach { [name, text] ->
            text?.let { found -> code.add("%L = %L\n", name, Texts.exact(found)) }
        }
        return code.build()
    }

    private fun effects(plan: ToolPlan): CodeBlock {
        val code = CodeBlock.builder()
        if (plan.isApprovalRequired) code.add("isApprovalRequired = true\n")
        if (plan.answer.isWrapped) code.add("isWrapped = true\n")
        val hints = plan.hints.entries.sortedBy { [hint, _] -> hint.ordinal }
        if (hints.isNotEmpty()) code.add("hints {\n⇥")
        hints.forEach { [hint, isSet] -> code.add("%L = %L\n", hint.property, isSet) }
        if (hints.isNotEmpty()) code.add("⇤}\n")
        return code.build()
    }

    private fun argument(name: String, parameter: ToolParameter): CodeBlock {
        val reserved = ", isReservedAllowed = true".takeIf { parameter.isReservedAllowed }
        val format = CodeBlock.of(
            "%T(%L, %T.%L, %L%L)",
            ClientTypes.format,
            Texts.exact(parameter.wireName),
            ClientTypes.style,
            parameter.style,
            parameter.isExploded,
            reserved.orEmpty(),
        )
        return CodeBlock.of("argument(%L, %T.%L, %L)\n", Texts.exact(name), ToolTypes.place, parameter.place, format)
    }

    private fun body(body: ToolBody): CodeBlock {
        val name = Texts.exact(body.argument.name)
        val fields = body.jsonFields.map(Texts::exact).joinToCode(", ")
        val listed = CodeBlock.of(", listOf(%L)", fields).takeIf { body.jsonFields.isNotEmpty() }
        val type = body.mediaType ?: return CodeBlock.of("formBody(%L%L)\n", name, listed ?: "")
        return CodeBlock.of("jsonBody(%L, %T.parse(%S))\n", name, ClientTypes.mediaType, type)
    }

    private fun schemas(plan: ToolPlan): CodeBlock {
        val code = CodeBlock.builder()
        code.add(schema("input", plan.input))
        plan.answer.output?.let { output -> code.add(schema("output", output)) }
        return code.build()
    }

    private fun schema(name: String, schema: ToolSchema): CodeBlock {
        val names = schema.definitions.map(Texts::exact).joinToCode(", ")
        val definitions = CodeBlock.of("listOf(%L),\n", names).takeIf { schema.definitions.isNotEmpty() }
        val code = CodeBlock.builder()
        code.add("%L(\n⇥", name)
        code.add("%L,\n", TextParts.listed(schema.content.toString()))
        definitions?.let(code::add)
        code.add("⇤)\n")
        return code.build()
    }
}
