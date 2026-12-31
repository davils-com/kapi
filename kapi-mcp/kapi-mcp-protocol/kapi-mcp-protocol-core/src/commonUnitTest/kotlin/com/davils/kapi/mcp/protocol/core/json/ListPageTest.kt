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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private fun pageOf(text: String): Outcome<ListPage, String> = ListPage.of(objectOf(text), "tools")

class ListPageTest : FunSpec({
    test("a page has its entries, the way to the next one and its freshness") {
        val read = pageOf("""{"tools":[{"name":"a"}],"nextCursor":"2","ttlMs":3000,"cacheScope":"public"}""")

        val page = read.shouldBeInstanceOf<Outcome.Success<ListPage>>().value
        page.entries shouldBe listOf(objectOf("""{"name":"a"}"""))
        page.next shouldBe "2"
        page.freshness shouldBe Freshness(timeToLive = 3.seconds, isShared = true)
        page.toString() shouldBe "ListPage(1 entries)"
    }

    test("an answer that says nothing about its freshness may not be kept") {
        val none = Freshness(timeToLive = Duration.ZERO, isShared = false)

        listOf("{}", """{"ttlMs":-1}""", """{"ttlMs":"3000","cacheScope":"private"}""").forEach { text ->
            Freshness.of(objectOf(text)) shouldBe none
        }
        none.hashCode() shouldBe Freshness(timeToLive = Duration.ZERO, isShared = false).hashCode()
        none shouldNotBe Freshness(timeToLive = 1.seconds, isShared = false)
        none shouldNotBe Freshness(timeToLive = Duration.ZERO, isShared = true)
        none.equals("none") shouldBe false
        none.toString() shouldBe "Freshness(0s, isShared=false)"
    }

    test("a page needs a list of objects") {
        listOf("{}", """{"tools":{}}""", """{"tools":[1]}""").forEach { text ->
            val _ = pageOf(text).shouldBeInstanceOf<Outcome.Failure<String>>()
        }
    }
})
