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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.generatedOf
import com.davils.kapi.codegen.core.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.schemas
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe

private const val MARKED: String = "Marked: {type: object, x-kapi-ignore: true, properties: {a: {type: string}}}"

private const val REFERENCE: String = $$"{$ref: '#/components/schemas/Marked'}"

private val referring: List<String> = listOf(
    "Pet: {type: array, items: $REFERENCE}",
    "Pet: {type: object, properties: {list: {type: array, items: $REFERENCE}}}",
    "Pet: {allOf: [$REFERENCE], properties: {b: {type: string}}}",
    "Pet: {oneOf: [$REFERENCE], discriminator: {propertyName: a}}",
)

class IgnoredSchemaTest : FunSpec({
    test("a schema that is ignored has no class and takes no name from another") {
        val lines = schemas(listOf(MARKED, "marked: {type: object, properties: {b: {type: string}}}"))
        val generated = generatedOf(lines)
        val kotlin = generated.files.map { file -> file.path.substringAfterLast('/') }

        generated.diagnostics.shouldBeEmpty()
        kotlin.filter { name -> name.endsWith(".kt") } shouldBe listOf("PetstoreMarked.kt")
        generated.files.none { file -> "val a:" in file.content } shouldBe true
    }

    referring.forEach { schema ->
        test("a reference to a schema that is ignored is refused: $schema") {
            val generation = generationOf(schemas(listOf(MARKED, schema)))

            generation.codes() shouldContain CodegenCodes.REFERENCE_UNSUPPORTED
        }
    }

    test("a property whose schema is ignored is left out with it") {
        val lines = schemas(listOf(MARKED, "Pet: {type: object, properties: {a: $REFERENCE, b: {type: string}}}"))

        generatedOf(lines).files.none { file -> "Marked" in file.content } shouldBe true
    }

    test("a schema that extends a union and is ignored is no member of it") {
        val base = "Base: {type: object, required: [kind], properties: {kind: {type: string}}, " +
            "discriminator: {propertyName: kind}}"
        val parent = $$"allOf: [{$ref: '#/components/schemas/Base'}]"
        val lines = schemas(listOf(base, "Kept: {$parent}", "Left: {$parent, x-kapi-ignore: true}"))

        generatedOf(lines).files.none { file -> "Left" in file.content } shouldBe true
    }
})
