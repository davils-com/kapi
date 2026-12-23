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

import com.davils.kapi.codegen.core.emit.Annotations
import com.davils.kapi.codegen.core.emit.Kotlin
import com.davils.kapi.codegen.core.emit.TypeNames
import com.davils.kapi.codegen.core.operation.plan.OperationPlan
import com.davils.kapi.codegen.core.operation.plan.ResponsePlan
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec

private val flow: ClassName = ClassName("kotlinx.coroutines.flow", "Flow")

internal class ResponseEmitter(private val types: TypeNames, private val visibility: KModifier) {
    fun type(operation: OperationPlan, self: ClassName, origin: String): TypeSpec {
        val builder = TypeSpec.interfaceBuilder(self)
        builder.addModifiers(visibility, KModifier.SEALED)
        builder.addAnnotation(Annotations.generated(origin))
        operation.responses.forEach { response ->
            builder.addType(Annotations.annotated(variant(self, response), origin))
        }
        return builder.build()
    }

    private fun fields(response: ResponsePlan): List<Pair<String, TypeName>> {
        val status = listOf(STATUS to INT).filter { response.status == null }
        val body = listOfNotNull(response.body).map { type -> BODY to types.of(type) }
        val stream = response.stream
        val isRaw = response.body == null && stream == null && response.accept.isNotEmpty()
        val content = listOf(CONTENT to Kotlin.byteString).filter { isRaw }
        val items = listOfNotNull(stream).map { found -> ITEMS to flow.parameterizedBy(types.of(found.item)) }
        val headers = response.headers.map { [name, _, type] -> name to types.of(type) }
        return buildList {
            addAll(status)
            addAll(body)
            addAll(content)
            addAll(items)
            addAll(headers)
        }
    }

    private fun variant(self: ClassName, response: ResponsePlan): TypeSpec {
        val fields = fields(response)
        if (fields.isEmpty()) return single(self, response.name)
        val constructor = FunSpec.constructorBuilder()
        val builder = TypeSpec.classBuilder(response.name)
        builder.addModifiers(KModifier.PUBLIC, KModifier.DATA)
        builder.addSuperinterface(self)
        fields.forEach { [field, type] ->
            constructor.addParameter(field, type)
            val property = PropertySpec.builder(field, type, visibility)
            property.initializer("%N", field)
            builder.addProperty(property.build())
        }
        builder.primaryConstructor(constructor.build())
        return builder.build()
    }

    private fun single(self: ClassName, name: String): TypeSpec {
        val builder = TypeSpec.objectBuilder(name)
        builder.addModifiers(KModifier.PUBLIC, KModifier.DATA)
        builder.addSuperinterface(self)
        return builder.build()
    }

    companion object {
        const val STATUS: String = "status"

        const val BODY: String = "body"

        const val CONTENT: String = "content"

        const val ITEMS: String = "items"
    }
}
