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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.destination.IpAddress
import com.davils.konnect.internetprotocol.network.IpNetwork
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val PROXY: String = "10.0.0.7"

private const val NEAR: String = "10.0.0.8"

private const val FORGED: String = "192.0.2.1"

private const val LONG: String = "2001:db8::1"

private const val CLIENT: String = "198.51.100.4"

private val addresses: ClientAddresses = ClientAddresses(
    setOf(IpNetwork.parse("10.0.0.0/24"), IpNetwork.parse("2001:db8:1::/48")),
)

private fun clientOf(connection: String?, vararg forwarded: String): String? {
    val address = connection?.let(IpAddress::parse)
    return addresses.of(address, forwarded.toList())?.toString()
}

class ClientAddressesTest : FunSpec({
    test("the client is the last address no trusted proxy has, whatever stands before it") {
        clientOf(PROXY, CLIENT) shouldBe CLIENT
        clientOf(PROXY, "192.0.2.1, $CLIENT, $NEAR") shouldBe CLIENT
        clientOf(PROXY, FORGED, CLIENT, "10.0.0.8,10.0.0.9") shouldBe CLIENT
        clientOf("::ffff:10.0.0.7", CLIENT) shouldBe CLIENT
        clientOf("2001:db8:1::7", "::ffff:$CLIENT") shouldBe CLIENT
    }

    test("an address may carry a port and brackets") {
        clientOf(PROXY, "$CLIENT:4711") shouldBe CLIENT
        clientOf(PROXY, "[$LONG]:4711") shouldBe LONG
        clientOf(PROXY, LONG) shouldBe LONG
    }

    test("nobody else is believed") {
        clientOf(CLIENT, FORGED) shouldBe CLIENT
        clientOf(null, FORGED) shouldBe null
        val proxy = IpAddress.parse(PROXY)
        ClientAddresses(emptySet()).of(proxy, listOf(CLIENT)) shouldBe proxy
    }

    test("what is no address ends the search at the last proxy known") {
        clientOf(PROXY) shouldBe PROXY
        clientOf(PROXY, "") shouldBe PROXY
        clientOf(PROXY, "$CLIENT, unknown") shouldBe PROXY
        clientOf(PROXY, "$CLIENT, unknown, 10.0.0.8") shouldBe NEAR
        clientOf(PROXY, "10.0.0.9, 10.0.0.8") shouldBe "10.0.0.9"
    }
})
