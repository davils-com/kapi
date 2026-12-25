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

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.SET
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.joinToCode

private const val SERIALIZER: String = "Closed"

private const val HOLDER: String = "unknownNames"

private const val VALUE: String = "value"

private const val NAMES: String = "names"

internal class ClosedCode(private val self: ClassName, private val known: Set<String>, members: Set<String>) {
    private val serializer: ClassName = self.nestedClass(SERIALIZER)

    private val holder: String = generateSequence(HOLDER) { name -> name + "_" }.first { name -> name !in members }

    val check: CodeBlock = CodeBlock.of("%M(%N)\n", Kotlin.unknownProperties, holder)

    fun annotate(builder: TypeSpec.Builder) {
        builder.addAnnotation(Annotations.serializedWith(serializer))
        builder.addAnnotation(Kotlin.keepGeneratedSerializer)
        builder.addAnnotation(Annotations.experimentalSerialization())
    }

    fun complete(builder: TypeSpec.Builder, visibility: KModifier?) {
        builder.addProperty(held())
        builder.addType(serializer(visibility))
    }

    private fun held(): PropertySpec {
        val property = PropertySpec.builder(holder, SET.parameterizedBy(STRING), KModifier.PRIVATE)
        property.addAnnotation(Kotlin.transient)
        property.mutable(true)
        property.initializer("emptySet()")
        return property.build()
    }

    private fun serializer(visibility: KModifier?): TypeSpec {
        val names = known.map { name -> Texts.exact(name) }.joinToCode(", ")
        val builder = TypeSpec.objectBuilder(serializer)
        visibility?.let { modifier -> builder.addModifiers(modifier) }
        builder.superclass(Kotlin.closedSerializer.parameterizedBy(self))
        builder.addSuperclassConstructorParameter("%T.generatedSerializer()", self)
        builder.addSuperclassConstructorParameter("setOf(%L)", names)
        builder.addFunction(told())
        return builder.build()
    }

    private fun told(): FunSpec {
        val function = FunSpec.builder("tell")
        function.addModifiers(KModifier.OVERRIDE)
        function.addParameter(VALUE, self)
        function.addParameter(NAMES, SET.parameterizedBy(STRING))
        function.addStatement("%N.%N = %N", VALUE, holder, NAMES)
        return function.build()
    }
}
