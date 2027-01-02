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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.LIST_PROMPTS
import com.davils.kapi.mcp.client.fixture.MINUTE
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.noteOf
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.toolNames
import com.davils.kapi.mcp.client.fixture.toolOf
import com.davils.kapi.mcp.client.fixture.toolsOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.internal.JsonLengths
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

private const val HALF: Int = MINUTE / 2

private const val PAGES: Int = 3

private const val LONG: Int = 10_000

private const val CURSOR: String = "cursor"

private fun nameOf(kind: String, number: Int): String = kind + number

class ListTest : FunSpec({
    test("the pages of a list are put together and kept as long as the server allows") {
        val time = TestTimeSource()
        val site = Site.modern {
            on(LIST) { asked ->
                val page = toolsOf(toolOf("a"), timeToLive = MINUTE, next = "2").takeIf { CURSOR !in asked.params }
                asked.result(page ?: toolsOf(toolOf("b"), timeToLive = HALF))
            }
        }
        val lists = mutableListOf<Int>()
        site.connected({ timeSource = time }) { connection ->
            repeat(2) { connection.toolNames() shouldBe listOf("a", "b") }
            lists += site.count(LIST)
            time += (HALF + 1).milliseconds
            connection.toolNames()
            lists += site.count(LIST)
            connection.refresh()
            connection.toolNames()
            lists += site.count(LIST)
        }
        lists shouldBe List(PAGES) { round -> (round + 1) * 2 }
    }

    test("a list ends where the limits say") {
        val site = Site.modern {
            on(LIST) { asked ->
                val number = count(LIST)
                asked.result(toolsOf(toolOf(nameOf("t", number)), next = nameOf("p", number)))
            }
        }
        site.connected({ limits { maxPages = PAGES } }) { connection -> connection.toolNames().size shouldBe PAGES }
        site.connected({ limits { maxEntries = 2 } }) { connection -> connection.toolNames().size shouldBe 2 }
    }

    test("the names of the pages count for the length of a list") {
        val site = Site.modern {
            on(LIST) { asked ->
                val next = "p".repeat(LONG) + count(LIST)
                asked.result(toolsOf(toolOf(nameOf("t", count(LIST))), next = next))
            }
        }
        site.connected({ limits { maxListLength = LONG * 2 } }) { connection -> connection.toolNames() }
        site.count(LIST) shouldBe 2
    }

    test("a list that names a page twice is not read") {
        val site = Site.modern { on(LIST) { asked -> asked.result(toolsOf(toolOf(), next = "same")) } }
        site.connected { connection ->
            connection.tools().failure() shouldBe
                RemoteFailure.Malformed("The server names the same page of a list twice")
        }
        site.count(LIST) shouldBe 2
    }

    test("an entry nobody can use is left out, the others stay") {
        val unsendable = """{"name":"bad","inputSchema":{"type":"object","properties":{"a":{"x-mcp-header":""}}}}"""
        val site = Site.modern {
            on(LIST) { asked -> asked.result(toolsOf(unsendable, toolOf(), "{}", toolOf(), """{"name":"half"}""")) }
        }
        val events = eventsOf(count = 5) { bus ->
            site.connected({ events = bus }) { connection -> connection.toolNames() shouldBe listOf(ECHO) }
        }
        val leftOut = events.drop(1).map { event -> event.substringAfter("Tool, ").substringBefore(',') }
        leftOut shouldBe listOf("bad", "", ECHO, "half")
    }

    test("templates and prompts without a name are left out") {
        val site = Site.modern {
            on("resources/templates/list") { asked -> asked.result("""{"resourceTemplates":[{}]}""") }
            on(LIST_PROMPTS) { asked -> asked.result("""{"prompts":[{}]}""") }
        }
        site.connected { connection ->
            connection.templates().value() shouldBe emptyList()
            connection.prompts().value() shouldBe emptyList()
        }
    }

    test("a change told while the list arrives is not forgotten") {
        val site = Site.older {
            on(LIST) { asked ->
                val list = asked.last(toolsOf(toolOf(), timeToLive = MINUTE))
                Served.stream(noteOf("tools/list_changed"), list).takeIf { isFirst(asked) } ?: Served.stream(list)
            }
        }
        site.connected { connection -> repeat(PAGES) { connection.toolNames() shouldBe listOf(ECHO) } }
        site.count(LIST) shouldBe 2
    }

    test("a list ends where the limits say how long it is") {
        val site = Site.modern {
            on(LIST) { asked ->
                val number = count(LIST)
                asked.result(toolsOf(toolOf(nameOf("t", number)), next = nameOf("p", number)))
            }
        }
        val length = JsonLengths.of(objectOf(toolOf("t1"))).toInt() + "p1".length
        listOf(length * 2 to 2, length * 2 - 1 to 1, 1 to 0).forEach { [limit, size] ->
            site.connected({ limits { maxListLength = limit } }) { connection ->
                connection.toolNames().size shouldBe size
            }
        }
    }
})
