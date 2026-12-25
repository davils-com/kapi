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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.core.destination.IpAddress
import com.davils.kapi.runtime.server.PeerAttributes
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import com.davils.konnect.internetprotocol.network.IpNetwork
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.ktor.server.application.Application
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val FIRST: String = "192.0.2.1"

private const val SECOND: String = "192.0.2.2"

private const val LOCAL: String = "127.0.0.1"

private const val SERVED: String = "200"

private const val REFUSED: String = "429"

private fun request(client: String): String = listOf(
    "GET $PROBE HTTP/1.1",
    "Host: localhost",
    "Connection: close",
    "X-Forwarded-For: $client",
).joinToString("", postfix = "\r\n") { line -> line + "\r\n" }

private suspend fun statusesOf(
    clients: List<String>,
    seen: MutableList<Peer> = mutableListOf(),
    transport: Application.() -> Unit = {},
    settings: ServerSettingsBuilder.() -> Unit = {},
): List<String> {
    val probe = Operation(name = "probe", method = "GET", path = PROBE) { request ->
        seen += request.peer
        reply(OK)
    }
    val statuses = mutableListOf<String>()
    val limited: ServerSettingsBuilder.() -> Unit = {
        rateLimit(requests = 1, per = 1.minutes)
        settings()
    }
    onCio(settings = limited, transport = transport, routes = { operation(probe) }) { port ->
        clients.mapTo(statuses) { client -> statusLineOf(port, request(client)).split(' ')[1] }
    }
    return statuses
}

class ProxiedPeerTest : FunSpec({
    test("behind a trusted proxy every client has its own quota").config(timeout = 20.seconds) {
        val seen = mutableListOf<Peer>()

        val statuses = statusesOf(listOf(FIRST, FIRST, SECOND, "$SECOND, $FIRST"), seen) {
            trustedProxies = setOf(IpNetwork.parse("$LOCAL/32"))
        }

        statuses shouldContainExactly listOf(SERVED, REFUSED, SERVED, REFUSED)
        val shown = "Peer(address=$LOCAL, certificates=0, identity=none, client=$FIRST)"
        seen.first().toString() shouldBe shown
    }

    test("without a trusted proxy a forwarding header changes nothing").config(timeout = 20.seconds) {
        val seen = mutableListOf<Peer>()

        statusesOf(listOf(FIRST, SECOND), seen) shouldContainExactly listOf(SERVED, REFUSED)
        statusesOf(listOf(FIRST, SECOND)) {
            trustedProxies = setOf(IpNetwork.parse("10.0.0.0/8"))
        } shouldContainExactly listOf(SERVED, REFUSED)

        seen shouldBe listOf(Peer(IpAddress.parse(LOCAL)))
    }

    test("an address the transport verified takes precedence").config(timeout = 20.seconds) {
        val seen = mutableListOf<Peer>()
        val verified = createApplicationPlugin("proxy-protocol") {
            onCall { call -> call.attributes.put(PeerAttributes.clientAddress, IpAddress.parse(SECOND)) }
        }

        statusesOf(clients = listOf(FIRST), seen = seen, transport = { install(verified) }) shouldBe listOf(SERVED)

        seen.map(Peer::clientAddress) shouldBe listOf(IpAddress.parse(SECOND))
    }
})
