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
import com.davils.kapi.codegen.core.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.kotlinOf
import com.davils.kapi.codegen.core.fixture.pet
import com.davils.kapi.codegen.core.fixture.sampleOf
import com.davils.kapi.codegen.core.fixture.schemas
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val DIGITS: Int = 400

private val huge: String = "9".repeat(DIGITS)

private val tiny: String = "0." + "0".repeat(DIGITS) + "1"

private val refused: List<String> = listOf(
    "{type: number, maximum: $huge}",
    "{type: number, exclusiveMinimum: -$huge}",
    "{type: integer, maximum: $huge}",
    "{type: number, const: $huge}",
    "{type: number, multipleOf: $huge}",
    "{type: number, multipleOf: $tiny}",
)

class NumberLimitsTest : FunSpec({
    refused.forEach { schema ->
        val shown = schema.replace(oldValue = huge, newValue = "huge").replace(oldValue = tiny, newValue = "tiny")
        test("a rule with a number no Double holds is refused at its place: $shown") {
            val generation = generationOf(schemas(pet("a: $schema")))

            generation.codes() shouldBe listOf(CodegenCodes.SCHEMA_UNSUPPORTED)
            generation.diagnostics.map { diagnostic -> diagnostic.location?.run { pointer.text } } shouldBe
                listOf("/components/schemas/Pet/properties/a")
        }
    }

    test("an enumeration of the format int32 is refused for a value no Int holds") {
        val generation = generationOf(schemas(listOf("Size: {type: integer, format: int32, enum: [1, 2147483648]}")))

        generation.codes() shouldBe listOf(CodegenCodes.SCHEMA_UNSUPPORTED)
        kotlinOf(listOf("Size: {type: integer, enum: [1, 2147483648]}"), "PetstoreSize") shouldContain "2_147_483_648L"
    }

    test("a default no Double holds is no value of a mock") {
        val sample = sampleOf("a: {type: number, default: $huge}", required = "a")

        sample shouldContain "a = 0.0"
        sample shouldNotContain "Infinity"
    }
})
