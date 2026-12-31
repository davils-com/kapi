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

import com.davils.kapi.mcp.client.fixture.ADDRESS
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.GREETED
import com.davils.kapi.mcp.client.fixture.INITIALIZE
import com.davils.kapi.mcp.client.fixture.INITIALIZED
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.METHOD_FIELD
import com.davils.kapi.mcp.client.fixture.OLDER
import com.davils.kapi.mcp.client.fixture.SESSION
import com.davils.kapi.mcp.client.fixture.SESSION_FIELD
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.VERSION_FIELD
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.noteOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.IOException

private const val FAREWELL: String = "DELETE"

class HandshakeTest : FunSpec({
    test("a server that needs a handshake gets one, with a session") {
        val site = Site.older()
        site.connected { connection ->
            val details = connection.open().value()
            details.protocolVersion shouldBe OLDER
            details.instructions shouldBe null
            connection.call(ECHO).value() shouldBe ToolResult.text("done")
            connection.close()
            connection.close()
            connection.call(ECHO).failure() shouldBe RemoteFailure.Closed
            connection.open().failure() shouldBe RemoteFailure.Closed
        }
        site.methods() shouldBe listOf(DISCOVER, INITIALIZE, INITIALIZED, LIST, CALL, FAREWELL)
        site.last(INITIALIZE).header(SESSION_FIELD) shouldBe null
        val later = site.asked.drop(2)
        later.map { asked -> asked.header(SESSION_FIELD) }.toSet() shouldBe setOf(SESSION)
        later.map { asked -> asked.header(VERSION_FIELD) }.toSet() shouldBe setOf(OLDER)
        site.last(CALL).header(METHOD_FIELD) shouldBe null
    }

    test("a session the server forgot is opened again, without another probe") {
        val site = Site.older {
            on(CALL) { asked -> Served.MISSING.takeIf { isFirst(asked) } ?: asked.result(DONE) }
        }
        val events = eventsOf(count = 3) { bus ->
            site.connected({ events = bus }) { connection -> connection.call(ECHO).value() }
        }
        events shouldBe listOf("Opened(notes, $OLDER)", "Lost(notes)", "Opened(notes, $OLDER)")
        listOf(DISCOVER, INITIALIZE, CALL).map(site::count) shouldBe listOf(1, 2, 2)
    }

    test("a server without sessions is not told that the connection closes") {
        val site = Site.older {
            on(INITIALIZE) { asked -> asked.result(GREETED) }
            on(CALL) { Served.MISSING }
        }
        site.connected { connection ->
            connection.call(ECHO).failure()
            connection.close()
        }
        site.count(FAREWELL) shouldBe 0
    }

    test("a server that does not say who it is or what it speaks is taken as far as it goes") {
        val nameless = Site.modern {
            on(DISCOVER) { asked ->
                val versions = """"supportedVersions":["2026-07-28"],"capabilities":{}"""
                asked.result("""{$versions,"ttlMs":0,"cacheScope":"private"}""")
            }
        }
        nameless.connected { connection ->
            val details = connection.open().value()
            val said = listOf(details.name, details.title, details.version, details.instructions)
            said.filterNotNull() shouldBe emptyList()
            details.toString() shouldBe "ServerDetails(2026-07-28, nameless)"
        }
        Site.older { on(INITIALIZE) { asked -> asked.result("{}") } }.connected { connection ->
            connection.open().failure() shouldBe RemoteFailure.Unsupported
        }
    }

    test("a server may report something before it greets") {
        val site = Site.older {
            on(INITIALIZE) { asked -> Served.stream(noteOf(name = "message", params = "{}"), asked.last(GREETED)) }
        }
        site.connected { connection -> connection.open().value().protocolVersion shouldBe OLDER }
    }

    test("a handshake the server refuses or does not hear the end of has no session") {
        val refusing = Site.older { on(INITIALIZE) { asked -> asked.refusal(code = -32_600) } }
        refusing.connected { connection ->
            val failure = connection.open().failure()
            failure.shouldBeInstanceOf<RemoteFailure.Refused>()
            connection.close()
        }
        val deaf = Site.older { on(INITIALIZED) { throw IOException("cut") } }
        deaf.connected { connection ->
            val failure = connection.open().failure()
            failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()
        }
        refusing.count(FAREWELL) shouldBe 0
    }

    test("a handshake that cannot be finished does not count") {
        val endpoint = RemoteEndpoint.Http(url = ADDRESS, secretHeaders = mapOf("X-Key" to "key"))
        val secrets = ArrayDeque(listOf("a", "a"))
        val site = Site.modern(endpoint) { on(INITIALIZE) { asked -> asked.result(GREETED) } }
        site.connected({
            mode = ConnectionMode.Handshake
            this.secrets = SecretSource { secrets.removeFirstOrNull()?.let(::Secret) }
        }) { connection ->
            secrets.removeFirst()
            connection.open().failure() shouldBe RemoteFailure.SecretMissing("key")
        }
        site.methods() shouldBe listOf(INITIALIZE)
    }

    test("a connection may insist on a kind of server") {
        val modern = Site.modern()
        val older = Site.older()
        older.connected({ mode = ConnectionMode.Stateless }) { connection ->
            connection.open().failure() shouldBe RemoteFailure.Rejected(status = 400)
        }
        older.connected({ mode = ConnectionMode.Handshake }) { connection -> connection.open().value() }
        older.methods() shouldBe listOf(DISCOVER, INITIALIZE, INITIALIZED)
        modern.connected({ mode = ConnectionMode.Handshake }) { connection ->
            connection.open().failure() shouldBe RemoteFailure.Refused(code = -32_601, message = "no")
        }
    }
})
