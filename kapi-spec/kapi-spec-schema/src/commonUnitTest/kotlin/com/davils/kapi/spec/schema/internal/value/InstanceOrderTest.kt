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

package com.davils.kapi.spec.schema.internal.value

import com.davils.kapi.spec.schema.RefusalReason
import com.davils.kapi.spec.schema.internal.Refusal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

private const val DEPTH: Int = 64
private const val LONG_TEXT: Int = 6_400
private const val STEPS_OF_LONG_TEXT: Long = 100L

private fun instance(text: String): Instance = InstanceReader(DEPTH).read(Json.parseToJsonElement(text))

private fun order(left: String, right: String): Int = InstanceOrder { }.compare(a = instance(left), b = instance(right))

class InstanceOrderTest : FunSpec({
    test("equal JSON values compare as equal") {
        order(left = """{"a": 1, "b": [2.0, "x"]}""", right = """{"b": [2, "x"], "a": 1.00}""") shouldBe 0
        listOf(
            "1" to "\"1\"",
            """["ab", "c"]""" to """["a", "bc"]""",
            """{"a": 1}""" to """{"b": 1}""",
            """{"a": 1}""" to """{"a": 2}""",
            "[1]" to "[1, 1]",
            "true" to "1",
            "null" to "false",
        ).forEach { [left, right] ->
            withClue("$left and $right") {
                order(left, right) shouldBe -order(left = right, right = left)
                (order(left, right) == 0) shouldBe false
            }
        }
    }

    test("a text that is the same object is not read again, an equal one is paid for") {
        val charged = ArrayList<Long>()
        val counting = InstanceOrder { steps -> charged += steps }
        val text = "a".repeat(LONG_TEXT)
        val first = Instance.ArrayValue(listOf(Instance.StringValue(text)))
        val second = Instance.ArrayValue(listOf(Instance.StringValue(text)))
        val copy = Instance.ArrayValue(listOf(Instance.StringValue("a" + "a".repeat(LONG_TEXT - 1))))
        counting.compare(a = first, b = second) shouldBe 0
        charged.sum() shouldBeLessThan 2L
        counting.compare(a = first, b = copy) shouldBe 0
        charged.sum() shouldBeGreaterThan STEPS_OF_LONG_TEXT - 1
    }

    test("the reader refuses depth beyond its limit") {
        val refusal = shouldThrow<Refusal> { InstanceReader(1).read(Json.parseToJsonElement("[[1]]")) }
        refusal.reason shouldBe RefusalReason.InstanceDepth
    }

    test("objects look keys up by order, not by hash") {
        val members = InstanceReader(4).read(Json.parseToJsonElement("""{"b": 1, "a": 2}""")) as Instance.ObjectValue
        members.indexOf("a") shouldBe 1
        members.indexOf("c") shouldBe null
        members.type shouldBe "object"
    }
})
