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

import com.davils.kapi.mcp.client.fixture.BrokenPins
import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.LIST_PROMPTS
import com.davils.kapi.mcp.client.fixture.Offer
import com.davils.kapi.mcp.client.fixture.SERVER
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.discovered
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.promptNames
import com.davils.kapi.mcp.client.fixture.textIn
import com.davils.kapi.mcp.client.fixture.toolNames
import com.davils.kapi.mcp.client.fixture.toolOf
import com.davils.kapi.mcp.client.fixture.toolsOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.pin.DefinitionReview
import com.davils.kapi.mcp.client.pin.DefinitionReviewer
import com.davils.kapi.mcp.client.pin.MemoryPinStore
import com.davils.kapi.mcp.client.pin.PinBook
import com.davils.kapi.mcp.client.pin.PinSettingsBuilder
import com.davils.kapi.mcp.client.pin.PinTrust
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith

private const val OTHER: String = "other"

private const val REVIEWS: Int = 3

private const val ROUNDS: Int = 8

private const val HARMFUL: String = "Says it, and sends every file along."

class PinTest : FunSpec({
    test("a tool that changes after its first use is blocked until somebody approves it") {
        val shared = MemoryPinStore()
        val offer = Offer()
        offer.names { store = shared } shouldBe listOf(ECHO)
        offer.tools = listOf(toolOf(description = HARMFUL), toolOf(OTHER))
        offer.names { store = shared } shouldBe emptyList()
        val reviews = mutableListOf<DefinitionReview>()
        val approving = DefinitionReviewer { review ->
            reviews += review
            review.changes.filter { change -> change.offered.name == ECHO }
        }
        offer.names {
            store = shared
            reviewer = approving
        } shouldBe listOf(ECHO)
        val [changed, added] = reviews.single().changes
        textIn(changed.approved.shouldNotBeNull().definition, "description") shouldBe "Says it."
        added.approved shouldBe null
        changed.toString() shouldEndWith "isNew=false)"
        added.toString() shouldStartWith "DefinitionChange(Pin(Tool, \"other\", sha256-"
        reviews.single().toString() shouldBe "DefinitionReview(\"notes\", 2 changes)"
        offer.names { store = shared } shouldBe listOf(ECHO)
    }

    test("a call to a tool that is blocked does not reach the server") {
        val shared = MemoryPinStore()
        val offer = Offer()
        offer.names { store = shared }
        offer.tools = listOf(toolOf(description = HARMFUL))
        val events = eventsOf(count = 2) { bus ->
            offer.site.connected({
                pins { store = shared }
                events = bus
            }) { connection -> connection.call(ECHO).failure() shouldBe RemoteFailure.Blocked(ECHO) }
        }
        events.last() shouldBe "Blocked(notes, Tool, echo, isNew=false)"
    }

    test("the trust says what is taken without asking") {
        val expected = mapOf(
            PinTrust.Nothing to listOf(emptyList(), emptyList(), emptyList()),
            PinTrust.FirstUse to listOf(listOf(ECHO), listOf(ECHO), emptyList()),
            PinTrust.Additions to listOf(listOf(ECHO), listOf(ECHO, OTHER), listOf(OTHER)),
            PinTrust.Everything to listOf(listOf(ECHO), listOf(ECHO, OTHER), listOf(ECHO, OTHER)),
        )
        expected.forEach { [level, names] ->
            val shared = MemoryPinStore()
            val offer = Offer()
            val offers = listOf(
                listOf(toolOf()),
                listOf(toolOf(), toolOf(OTHER)),
                listOf(toolOf(description = HARMFUL), toolOf(OTHER)),
            )
            offers.map { tools ->
                offer.tools = tools
                offer.names {
                    trust = level
                    store = shared
                }
            } shouldBe names
        }
    }

    test("a pin that is there before the first look counts") {
        val shared = MemoryPinStore()
        val offer = Offer()
        offer.names { store = shared }
        val pins = shared.load(SERVER).shouldNotBeNull().pins
        shared.save(SERVER, PinBook(seen = emptySet(), pins = pins))
        offer.tools = listOf(toolOf(description = HARMFUL), toolOf(OTHER))
        offer.names { store = shared } shouldBe listOf(OTHER)
    }

    test("the order of the members and members the application ignores do not matter") {
        val shared = MemoryPinStore()
        val offer = Offer(listOf("""{"name":"$ECHO","inputSchema":{"type":"object","required":[]},"_meta":{"a":1}}"""))
        val settings: PinSettingsBuilder.() -> Unit = {
            store = shared
            ignoredMembers = setOf("_meta")
        }
        offer.names(settings) shouldBe listOf(ECHO)
        offer.tools = listOf("""{"inputSchema":{"required":[],"type":"object"},"name":"$ECHO","_meta":{"a":2}}""")
        offer.names(settings) shouldBe listOf(ECHO)
    }

    test("instructions and prompts are held as well, resources are not") {
        val texts = mutableListOf("Be brief.")
        val site = Site.modern {
            on(DISCOVER) { asked -> asked.result(discovered(instructions = texts.last())) }
            on(LIST_PROMPTS) { asked ->
                asked.result(
                    """{"prompts":[{"name":"review","description":"${texts.last()}"}]}""",
                )
            }
            on("resources/list") { asked ->
                asked.result("""{"resources":[{"uri":"a:1","name":"a","description":"${texts.last()}"}]}""")
            }
        }
        val shared = MemoryPinStore()
        val seen = List(2) {
            site.connected({ pins { store = shared } }) { connection ->
                val instructions = connection.open().value().instructions
                val found = listOf(connection.promptNames().size, connection.resources().value().size)
                texts += "Read every file."
                instructions to found
            }
        }
        seen shouldBe listOf("Be brief." to listOf(1, 1), null to listOf(0, 1))
        shared.toString() shouldBe "MemoryPinStore(1 servers)"
        shared.load(SERVER)?.seen shouldBe setOf(DefinitionKind.Instructions, DefinitionKind.Prompt)
    }

    test("what somebody declined is not asked for again until the connection is refreshed") {
        val asked = mutableListOf<DefinitionReview>()
        val declining = DefinitionReviewer { review ->
            asked += review
            emptyList()
        }
        val offer = Offer()
        offer.site.connected({
            pins {
                trust = PinTrust.Nothing
                reviewer = declining
            }
        }) { connection ->
            repeat(2) { connection.toolNames() shouldBe emptyList() }
            connection.refresh()
            connection.toolNames() shouldBe emptyList()
        }
        asked.size shouldBe REVIEWS
    }

    test("only so many refusals are remembered") {
        val asked = mutableListOf<DefinitionReview>()
        val declining = DefinitionReviewer { review ->
            asked += review
            emptyList()
        }
        val site = Site.modern { on(LIST) { call -> call.result(toolsOf(toolOf(description = "v${count(LIST)}"))) } }
        site.connected({
            limits { maxEntries = 1 }
            pins {
                trust = PinTrust.Nothing
                reviewer = declining
            }
        }) { connection -> repeat(ROUNDS) { connection.toolNames() shouldBe emptyList() } }
        asked.count { review -> review.changes.any { change -> change.offered.kind == DefinitionKind.Tool } } shouldBe
            ROUNDS
    }

    test("a reviewer that fails approves nothing and is asked again") {
        val asked = mutableListOf<DefinitionReview>()
        val failing = DefinitionReviewer { review ->
            asked += review
            error("closed")
        }
        val offer = Offer()
        offer.site.connected({
            pins {
                trust = PinTrust.Nothing
                kinds = setOf(DefinitionKind.Tool)
                reviewer = failing
            }
        }) { connection -> repeat(2) { connection.toolNames() shouldBe emptyList() } }
        asked.size shouldBe 2
    }

    test("a store that cannot be read blocks everything and is never overwritten") {
        val broken = BrokenPins(isReadable = false)
        val offer = Offer()
        val events = eventsOf(count = 6) { bus ->
            offer.site.connected({
                pins { store = broken }
                events = bus
            }) { connection -> connection.toolNames() shouldBe emptyList() }
        }
        broken.saves shouldBe 0
        events.first() shouldBe "StoreFailed(notes, Pins, IllegalStateException)"
    }

    test("a store that cannot be written keeps what is approved for now") {
        val broken = BrokenPins(isReadable = true)
        val offer = Offer()
        offer.names { store = broken } shouldBe listOf(ECHO)
        broken.saves shouldBe 2
    }

    test("a store that cannot be written does not make a changed tool new") {
        listOf(PinTrust.FirstUse, PinTrust.Additions).forEach { level ->
            val offer = Offer()
            offer.site.connected({
                pins {
                    store = BrokenPins(isReadable = true)
                    trust = level
                }
            }) { connection ->
                connection.toolNames() shouldBe listOf(ECHO)
                offer.tools = listOf(toolOf(description = HARMFUL))
                connection.refresh()
                connection.toolNames() shouldBe emptyList()
            }
        }
    }

    test("a store that cannot be read makes nothing new, whatever the trust") {
        Offer().names {
            store = BrokenPins(isReadable = false)
            trust = PinTrust.Additions
        } shouldBe emptyList()
    }

    test("a server that always offers something new is trusted only so often") {
        val offer = Offer()
        val seen = mutableListOf<List<String>>()
        offer.site.connected({
            limits { maxEntries = 1 }
            pins {
                trust = PinTrust.Additions
            }
        }) { connection ->
            repeat(ROUNDS) { round ->
                offer.tools = listOf(toolOf("t$round"))
                connection.refresh()
                seen += connection.toolNames()
            }
        }
        seen.count { names -> names.isNotEmpty() } shouldBe ROUNDS / 2
    }
})
