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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.codec.internal.fixture.Colliding
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val FEW: Int = 3

private const val MANY: Int = 200

private const val COLLIDING: Int = 4_000

private const val MOST_EQUALS: Int = 40_000

private fun nameOf(number: Int): String = "k$number"

private fun membersOf(count: Int): Map<String, Int> {
    val members = Members<String, Int>()
    repeat(count) { number -> members.add(nameOf(number), number) }
    return members.build()
}

private fun plainOf(count: Int): Map<String, Int> = (0 until count).associateBy(::nameOf)

class MembersTest : FunSpec({
    listOf(FEW, MANY).forEach { count ->
        test("are a map of $count members in their order") {
            val members = membersOf(count)

            members shouldBe plainOf(count)
            plainOf(count) shouldBe members
            members.hashCode() shouldBe plainOf(count).hashCode()
            members.toString() shouldBe plainOf(count).toString()
            members.keys.toList() shouldContainExactly plainOf(count).keys.toList()
            members["k1"] shouldBe 1
            members["none"] shouldBe null
            members.containsKey("k1") shouldBe true
            members.containsKey("none") shouldBe false
            members.entries.contains(plainOf(count).entries.first()) shouldBe true
            members.entries.contains(membersOf(count + 1).entries.last()) shouldBe false
            members.entries.first() shouldBe plainOf(count).entries.first()
            members.entries.first() shouldNotBe members.entries.last()
            members.entries.first() shouldNotBe "k0=0"
        }

        test("tell a repeated name among $count and keep its last value") {
            val members = Members<String, Int>()
            repeat(count) { number -> members.add(nameOf(number), number) shouldBe true }

            members.add("k0", count) shouldBe false

            members.size shouldBe count
            members.build()["k0"] shouldBe count
        }
    }

    test("never compare every pair of keys that share a hash code") {
        val comparisons = ArrayList<Int>()
        val members = Members<Colliding, Int>()

        repeat(COLLIDING) { number -> members.add(Colliding(number) { comparisons += number }, number) }

        members.size shouldBe COLLIDING
        comparisons.size shouldBeLessThan MOST_EQUALS
    }
})
