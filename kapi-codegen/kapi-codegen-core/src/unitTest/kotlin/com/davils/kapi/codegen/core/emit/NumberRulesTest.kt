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

import com.davils.kapi.codegen.core.fixture.KotlinCompilation
import com.davils.kapi.codegen.core.fixture.generatedOf
import com.davils.kapi.codegen.core.fixture.kotlinOf
import com.davils.kapi.codegen.core.fixture.pet
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.validate
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.string.shouldContain

private const val PET: String = "com.example.petstore.model.PetstorePet"

private const val MINIMUM: String = "kapi.runtime.constraint.minimum"

private const val MAXIMUM: String = "kapi.runtime.constraint.maximum"

private const val MULTIPLE: String = "kapi.runtime.constraint.multiple-of"

private const val TENTH: Float = 0.1f

private const val THREE_TENTHS: Float = 0.3f

private const val HALF: Double = 0.5

private const val PROPERTIES: Int = 6

private val measured: List<String> = pet(
    "low: {type: number, minimum: 0}",
    "above: {type: number, exclusiveMinimum: 0}",
    "below: {type: number, exclusiveMaximum: 1}",
    "all: {type: array, items: {type: number, maximum: 0.5}}",
    "single: {type: number, format: float, maximum: 0.1}",
    "steps: {type: number, format: float, multipleOf: 0.1}",
    required = "low, above, below, all, single, steps",
)

private fun ClassLoader.codesOf(vararg values: Any): List<String> {
    val constructors = loadClass(PET).constructors
    val constructor = constructors.first { candidate -> candidate.parameterCount == PROPERTIES }
    val pet = constructor.newInstance(*values) as Validatable
    return pet.validate("pet").violations.map { violation -> violation.code.toString() }
}

class NumberRulesTest : FunSpec({
    test("a generated model keeps its limits exactly and reports what is no number") {
        KotlinCompilation.loaded(generatedOf(schemas(measured)).files) { loader ->
            loader.codesOf(0.0, HALF, HALF, listOf(HALF), TENTH, THREE_TENTHS) shouldContainExactly emptyList()
            loader.codesOf(
                Double.NaN,
                Double.NaN,
                Double.NaN,
                listOf(HALF, Double.NaN),
                Float.NaN,
                Float.NaN,
            ) shouldContainExactly listOf(MINIMUM, MINIMUM, MAXIMUM, MAXIMUM, MAXIMUM, MULTIPLE)
        }
    }

    test("a rule of an unsigned number is exact within its range and a Double beyond it") {
        val beyond = "36893488147419103232"
        val kotlin = kotlinOf(
            pet(
                "least: {type: integer, format: uint64, minimum: 18446744073709551615}",
                "most: {type: integer, format: uint64, maximum: $beyond}",
                "steps: {type: integer, format: uint64, multipleOf: $beyond}",
                "signed: {type: integer, format: uint64, minimum: -$beyond}",
            ),
        )
        val text = kotlin.replace(oldValue = "_", newValue = "")

        text shouldContain "if (least < 18446744073709551615UL)"
        text shouldContain "if (most.toDouble() > "
        text shouldContain "isMultipleOf(steps.toDouble(), "
        text shouldContain "if (signed.toDouble() < -"
    }
})
