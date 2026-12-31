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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.GeneratedFileKind
import com.davils.kapi.codegen.core.GeneratedPlatform
import com.davils.kapi.codegen.core.emit.Annotations
import com.davils.kapi.codegen.core.emit.Sources
import com.davils.kapi.codegen.core.emit.TextParts
import com.davils.kapi.codegen.core.emit.Texts
import com.davils.kapi.codegen.core.operation.plan.OperationPlan
import com.davils.kapi.codegen.core.options.GeneratorOptions
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.model.path.Method
import com.davils.kore.core.annotation.DavilsInternal
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeSpec

private const val CONTENT: String = "content"

private const val PATHS: String = "paths"

private const val ADDITIONAL: String = "additionalOperations"

internal class DocumentEmitter(
    private val options: GeneratorOptions,
    private val origin: String,
    private val findings: Findings,
) {
    private val holder: ClassName = ServerNames.document(options)

    fun emit(document: Document, operations: List<OperationPlan>): List<GeneratedFile> {
        if (operations.isEmpty()) return emptyList()
        val places = operations.associate { operation -> operation.name to placeOf(operation) }
        val text = OpenApi.bundle(document, places) { message, location ->
            findings.error(CodegenCodes.DOCUMENT_UNSUPPORTED, message, location)
        }
        val file = FileSpec.builder(holder)
        file.addType(type(document.info.version, text))
        return listOf(
            GeneratedFile(
                path = holder.canonicalName.replace(oldChar = '.', newChar = '/') + ".kt",
                kind = GeneratedFileKind.Kotlin,
                content = Sources.of(file),
                platform = GeneratedPlatform.JvmAndNative,
            ),
        )
    }

    private fun type(version: String, text: String): TypeSpec {
        val held = PropertySpec.builder(DOCUMENT, ServerTypes.document)
        val name = Texts.exact(options.apiName)
        held.initializer("%T(%L, %L, ::%N)", ServerTypes.document, name, Texts.exact(version), CONTENT)
        val builder = TypeSpec.objectBuilder(holder)
        builder.addModifiers(KModifier.INTERNAL)
        builder.addAnnotation(Annotations.generated(origin))
        builder.addProperty(held.build())
        builder.addFunction(content(text))
        return builder.build()
    }

    private fun content(text: String): FunSpec {
        val function = FunSpec.builder(CONTENT)
        function.addModifiers(KModifier.PRIVATE)
        function.returns(LIST.parameterizedBy(STRING))
        function.addCode("return %L\n", TextParts.listed(text))
        return function.build()
    }

    private fun placeOf(operation: OperationPlan): JsonPointer {
        val method = Method.entries.firstOrNull { known -> known.keyword.uppercase() == operation.method }
        val member = method?.let { known -> listOf(known.keyword) } ?: listOf(ADDITIONAL, operation.method)
        return JsonPointer.of(listOf(PATHS, operation.path) + member)
    }

    companion object {
        const val DOCUMENT: String = "document"
    }
}
