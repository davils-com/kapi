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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.openapi.CompatibilityCodes
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val UNMARKED: String = """
    |paths:
    |  /pets:
    |    get:
    |      operationId: listPets
    |      responses:
    |        '200': {description: The pets}
"""

private const val LISTING: String = "listPets"

private const val REMOVED: String = "tool-removed"

private const val RENAMED: String = "tool-renamed"

private const val OPENED: String = "tool-argument-opened"

private fun marked(mark: String): String {
    val operation = UNMARKED.replace(oldValue = LISTING, newValue = "$LISTING\n    |      x-kapi-mcp: $mark")
    return operation.trimMargin()
}

private val plain: String = marked("true")

private val pets: String = marked("pets")

private val hidden: String = marked("{hidden: [note]}")

private val fixed: String = marked("{fixed: {note: a}}")

class ToolRulesTest : FunSpec({
    context("a tool") {
        test("that goes breaks clients and one that comes informs them") {
            val unmarked = UNMARKED.trimMargin()

            (plain to unmarked).outcome() shouldBe listOf(REMOVED to clientsBreak)
            (pets to marked("false")).outcome() shouldBe listOf(REMOVED to clientsBreak)
            (unmarked to plain).outcome() shouldBe listOf("tool-added" to bothInformed)
            (unmarked to marked("false")).outcome().shouldBeEmpty()
        }

        test("is the same however its mark is written") {
            (plain to marked("listPets")).outcome().shouldBeEmpty()
            (pets to marked("{name: pets, as: tool}")).outcome().shouldBeEmpty()
        }

        test("breaks clients with another name") {
            val renamed = plain to marked("{name: pets}")

            renamed.outcome() shouldBe listOf(RENAMED to clientsBreak)
            renamed.changes().single().message shouldContain """from "listPets" to "pets""""
            (pets to plain).outcome() shouldBe listOf(RENAMED to clientsBreak)
        }

        test("leaves another operation id to the operation") {
            val renamed = plain.replace(oldValue = LISTING, newValue = "readPets")

            (plain to renamed).rules() shouldBe listOf("operation-id-changed")
        }

        test("breaks clients when it becomes a resource or gets another uri") {
            val first = marked("{as: resource, uri: 'pets://all'}")
            val second = marked("{as: resource, uri: 'pets://every'}")
            val broken = listOf("tool-address-changed" to clientsBreak)

            (plain to first).outcome() shouldBe broken
            (first to second).outcome() shouldBe broken
        }

        test("informs about its hints and its approval") {
            val informed = listOf("tool-effects-changed" to bothInformed)

            (plain to marked("{approval: true}")).outcome() shouldBe informed
            (marked("{hints: {openWorld: true}}") to marked("{hints: {openWorld: false}}")).outcome() shouldBe informed
        }
    }

    context("the arguments of a tool") {
        test("break clients when they are taken away") {
            val taken = listOf("tool-argument-hidden" to clientsBreak)

            (plain to hidden).outcome() shouldBe taken
            (plain to fixed).outcome() shouldBe taken
        }

        test("break clients when they lose their fixed value, and inform them when they were only hidden") {
            (fixed to plain).outcome() shouldBe listOf(OPENED to clientsBreak)
            (hidden to plain).outcome() shouldBe listOf(OPENED to bothInformed)
            (marked("{hidden: [note], fixed: {note: a}}") to plain).outcome() shouldBe
                listOf(OPENED to clientsBreak)
        }

        test("inform about another fixed value") {
            (marked("{fixed: {note: a, day: b}}") to marked("{fixed: {note: c, day: b}}")).outcome() shouldBe
                listOf("tool-argument-changed" to bothInformed)
        }
    }

    context("the codes") {
        test("name every rule of a tool") {
            val rules = CompatibilityCodes.all.map { code -> code.value.substringAfterLast('.') }

            listOf(REMOVED, "tool-added", RENAMED, OPENED).forEach { rule -> rules shouldContain rule }
        }
    }
})
