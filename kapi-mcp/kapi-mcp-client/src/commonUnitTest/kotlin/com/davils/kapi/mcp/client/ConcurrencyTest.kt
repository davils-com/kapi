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

import com.davils.kapi.mcp.client.fixture.Authority
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.fixture.STATELESS
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.discovered
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.toolNames
import com.davils.kapi.mcp.client.fixture.value
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlin.time.Duration.Companion.milliseconds

private const val MANY: Int = 8

private suspend fun <T> atOnce(block: suspend () -> T): Set<T> = coroutineScope {
    val asking = List(MANY) { async { block() } }
    asking.awaitAll().toSet()
}

class ConcurrencyTest : FunSpec({
    test("many who ask at once open one connection and read one list") {
        val site = Site.modern {
            on(DISCOVER) { asked ->
                yield()
                asked.result(discovered())
            }
        }
        site.connected { connection -> atOnce { connection.toolNames() } shouldBe setOf(listOf(ECHO)) }
        listOf(DISCOVER, LIST).map(site::count) shouldBe listOf(1, 1)
    }

    test("many who need a login cause one") {
        val authority = Authority(isLasting = false)
        val site = Site.modern { authority.guard(this) }
        site.connected({
            login { grant = authority.grant }
        }) { connection ->
            connection.toolNames()
            authority.accepted.clear()
            atOnce { connection.call(ECHO).value() }.size shouldBe 1
        }
        authority.visits.size shouldBe 2
    }

    test("a connection closed while it opens stays closed") {
        val opening = CompletableDeferred<Unit>()
        val closing = CompletableDeferred<Unit>()
        val site = Site.modern {
            on(DISCOVER) { asked ->
                opening.complete(Unit)
                closing.await()
                asked.result(discovered())
            }
        }
        site.connected { connection ->
            coroutineScope {
                val opened = async { connection.open() }
                opening.await()
                connection.close()
                closing.complete(Unit)
                opened.await().failure() shouldBe RemoteFailure.Closed
            }
        }
        site.count(CALL) shouldBe 0
    }

    test("who gives up while a connection opens leaves nothing behind") {
        val site = Site.modern {
            on(DISCOVER) { asked ->
                if (isFirst(asked)) awaitCancellation()
                asked.result(discovered())
            }
        }
        site.connected { connection ->
            withTimeoutOrNull(100.milliseconds) { connection.open() } shouldBe null
            connection.open().value().protocolVersion shouldBe STATELESS
        }
    }

    test("a line that ends late says nothing about the one after it") {
        val receivers = mutableListOf<LineReceiver>()
        val program = Program { asked -> Program.answerOf(asked) }
        val line = object : ServerLine by program {
            override suspend fun open(receiver: LineReceiver): RemoteFailure? {
                receivers += receiver
                return program.open(receiver)
            }
        }
        val events = eventsOf(count = 4) { bus ->
            val connection = connection(line, "notes") { events = bus }
            connection.open().value()
            receivers.first().ended()
            connection.open().value()
            receivers.first().ended()
            connection.open().value()
            connection.close()
            receivers.last().ended()
        }
        val opened = "Opened(notes, $STATELESS)"
        events shouldBe listOf(opened, "Lost(notes)", opened, "Closed(notes)")
        program.opened shouldBe 2
    }
})
