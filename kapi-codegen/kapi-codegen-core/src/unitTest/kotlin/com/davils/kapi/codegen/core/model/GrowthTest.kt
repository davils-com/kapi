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

import com.davils.kapi.codegen.core.fixture.kotlinOf
import com.davils.kapi.codegen.core.fixture.refusedOf
import com.davils.kapi.codegen.core.fixture.schemas
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.seconds

private const val DIAMONDS: Int = 60

private const val FEW: Int = 100

private const val MANY: Int = 120

private const val DEEP: Int = 200

private const val WIDE: Int = 10

private const val NESTED: Int = 40

private fun nameOf(index: Int): String = "S" + index.toString().padStart(length = 4, padChar = '0')

private fun reference(index: Int): String = $$"{$ref: '#/components/schemas/$${nameOf(index)}'}"

private fun own(index: Int, count: Int = 1): String {
    val names = List(count) { number -> "p${index}x$number: {type: string}" }
    return "properties: {${names.joinToString()}}"
}

private fun chained(length: Int, count: Int = 1): List<String> {
    val base = "${nameOf(0)}: {type: object, ${own(0, count)}}"
    val others = (1..<length).map { index ->
        "${nameOf(index)}: {allOf: [${reference(index - 1)}], ${own(index, count)}}"
    }
    return listOf(base) + others
}

private suspend fun refusals(lines: List<String>): List<String> =
    refusedOf(schemas(lines)).diagnostics.map { diagnostic -> diagnostic.message }

class GrowthTest : FunSpec({
    context("a small document whose parts multiply each other") {
        test("composes a schema that many paths lead to once").config(timeout = 20.seconds) {
            val levels = (1..DIAMONDS).map { index ->
                "${nameOf(index)}: {allOf: [${reference(index - 1)}, ${reference(index - 1)}]}"
            }
            val base = "${nameOf(0)}: {type: object, ${own(0)}}"
            val kotlin = kotlinOf(listOf(base) + levels, "Petstore" + nameOf(DIAMONDS))

            kotlin shouldContain "public val p0x0: String? = null"
        }

        test("may inherit through a long chain") {
            kotlinOf(chained(FEW), "Petstore" + nameOf(FEW - 1)) shouldContain "public val p0x0: String? = null"
        }

        test("is refused once when its classes would copy too many inherited properties").config(timeout = 20.seconds) {
            val copied = refusals(chained(length = MANY, count = WIDE))

            copied.size shouldBe 1
            copied.single() shouldContain "allOf that copies many times more inherited properties"
        }

        test("is refused when it inherits through too many schemas") {
            val length = DEEP
            val downwards = (0..<length - 1).map { index ->
                "${nameOf(index)}: {allOf: [${reference(index + 1)}]}"
            }
            val base = "${nameOf(length - 1)}: {type: object, ${own(0)}}"

            refusals(downwards + base).first() shouldContain "allOf that inherits through more than 128 schemas"
        }

        test("is refused when its references lead through too many others") {
            val lists = (0..<DEEP).map { index -> "${nameOf(index)}: {type: array, items: ${reference(index + 1)}}" }
            val last = "${nameOf(DEEP)}: {type: string}"

            refusals(lists + last).first() shouldContain "leads through more than 32 others"
        }

        test("is refused when its types nest too deep") {
            val open = "{type: array, items: ".repeat(NESTED)
            val close = "}".repeat(NESTED)
            val lists = (0..<WIDE).map { index -> "${nameOf(index)}: $open${reference(index + 1)}$close" }
            val last = "${nameOf(WIDE)}: {type: string}"

            refusals(lists + last).first() shouldContain "types nested more than 128 deep"
        }
    }
})
