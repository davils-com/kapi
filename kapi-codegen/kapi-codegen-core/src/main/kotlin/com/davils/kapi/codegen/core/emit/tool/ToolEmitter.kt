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

import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.GeneratedFileKind
import com.davils.kapi.codegen.core.emit.Annotations
import com.davils.kapi.codegen.core.emit.Sources
import com.davils.kapi.codegen.core.emit.TextParts
import com.davils.kapi.codegen.core.emit.Texts
import com.davils.kapi.codegen.core.options.GeneratorOptions
import com.davils.kapi.codegen.core.options.Visibility
import com.davils.kapi.codegen.core.tool.plan.ToolPlan
import com.davils.kapi.codegen.core.tool.plan.ToolSet
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeSpec

private const val PACKAGE: String = ".tool"
private const val SUFFIX: String = "Tools"
private const val TOOL: String = "Tool"
private const val TOOLS: String = "tools"
private const val OFFER: String = "offer"
private const val DEFINITIONS: String = "definitions"
private val modifiers: Map<Visibility, KModifier> = mapOf(
    Visibility.Public to KModifier.PUBLIC,
    Visibility.Internal to KModifier.INTERNAL,
)

internal class ToolEmitter(private val options: GeneratorOptions, private val origin: String) {
    private val holder: ClassName =
        ClassName(options.packageName + PACKAGE, options.typePrefix + options.apiName + SUFFIX)
    private val visibility: KModifier = modifiers.getValue(options.visibility)

    fun emit(version: String, tools: ToolSet): GeneratedFile {
        val file = FileSpec.builder(holder)
        file.addType(type(version, tools))
        return GeneratedFile(
            path = holder.canonicalName.replace(oldChar = '.', newChar = '/') + ".kt",
            kind = GeneratedFileKind.Kotlin,
            content = Sources.of(file),
        )
    }

    private fun type(version: String, tools: ToolSet): TypeSpec {
        val builder = TypeSpec.objectBuilder(holder)
        builder.addModifiers(visibility)
        builder.addAnnotation(Annotations.generated(origin))
        builder.addProperty(property(version))
        builder.addFunction(offered(tools))
        tools.tools.forEach { tool -> builder.addFunction(function(tool)) }
        tools.definitions?.let { text -> builder.addFunction(definitions(text)) }
        return builder.build()
    }

    private fun property(version: String): PropertySpec {
        val name = Texts.exact(options.apiName)
        val code = CodeBlock.of("%M(%L, %L) { %N() }", ToolTypes.operationTools, name, Texts.exact(version), OFFER)
        val property = PropertySpec.builder(TOOLS, ToolTypes.tools, visibility)
        property.initializer(code)
        return property.build()
    }

    private fun offered(tools: ToolSet): FunSpec {
        val function = FunSpec.builder(OFFER)
        function.addModifiers(KModifier.PRIVATE)
        function.receiver(ToolTypes.builder)
        if (tools.definitions != null) function.addCode("%N(::%N)\n", DEFINITIONS, DEFINITIONS)
        tools.tools.forEach { tool -> function.addCode("%N()\n", nameOf(tool)) }
        return function.build()
    }

    private fun function(tool: ToolPlan): FunSpec {
        val function = FunSpec.builder(nameOf(tool))
        function.addModifiers(KModifier.PRIVATE)
        function.receiver(ToolTypes.builder)
        function.addCode(ToolCode.of(tool))
        return function.build()
    }

    private fun definitions(text: String): FunSpec {
        val function = FunSpec.builder(DEFINITIONS)
        function.addModifiers(KModifier.PRIVATE)
        function.returns(LIST.parameterizedBy(STRING))
        function.addCode("return %L\n", TextParts.listed(text))
        return function.build()
    }

    private fun nameOf(tool: ToolPlan): String = tool.call.operation + TOOL
}
