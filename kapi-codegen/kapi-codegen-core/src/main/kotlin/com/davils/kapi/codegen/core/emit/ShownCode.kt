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

package com.davils.kapi.codegen.core.emit

import com.davils.kapi.codegen.core.model.plan.isMasked
import com.davils.kapi.codegen.core.operation.plan.HeaderPlan
import com.davils.kapi.codegen.core.operation.plan.ResponsePlan
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.STRING

private const val MASK: String = "****"

private const val BODY: String = "body"

internal object ShownCode {
    fun function(name: String, fields: List<ShownField>): FunSpec {
        val template = CodeBlock.builder()
        template.add("%S", "$name(")
        fields.forEachIndexed { index, field ->
            val separator = ", ".takeIf { index > 0 }.orEmpty()
            template.add(" + %S + ", "$separator${field.name}=")
            template.add(shown(field, CodeBlock.of("this.%N", field.name)))
        }
        template.add(" + %S", ")")
        return returning(template.build())
    }

    fun variant(name: String, fields: List<String>, known: List<ShownField>): FunSpec? {
        val declared = known.associateBy(ShownField::name)
        val shown = fields.map { field -> declared[field] ?: ShownField(field) }
        val isPlain = shown.none { field -> field.isMasked || field.isForeign }
        return function(name, shown).takeUnless { isPlain }
    }

    fun fieldsOf(response: ResponsePlan, fields: List<HeaderPlan> = response.headers): List<ShownField> {
        val headers = fields.map { [name, _, type] -> name to type }
        val declared = listOfNotNull(response.body).map { type -> BODY to type } + headers
        return declared.map { [name, type] ->
            ShownField(name = name, isMasked = type.isMasked(), isForeign = ShownField.isForeign(type))
        }
    }

    fun wrapper(name: String, field: ShownField): FunSpec =
        returning(CodeBlock.of("%S + %L + %S", "$name(", shown(field, CodeBlock.of("%N", field.name)), ")"))

    private fun returning(text: CodeBlock): FunSpec {
        val function = FunSpec.builder("toString")
        function.addModifiers(KModifier.OVERRIDE)
        function.returns(STRING)
        function.addStatement("return %L", text)
        return function.build()
    }

    private fun shown(field: ShownField, value: CodeBlock): CodeBlock {
        val escaped = CodeBlock.of("%T.of(%L)", Kotlin.shownText, value).takeIf { field.isForeign } ?: value
        return CodeBlock.of("%S", MASK).takeIf { field.isMasked } ?: escaped
    }
}
