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
import com.davils.konnect.internetprotocol.address.Ipv6Address
import com.davils.konnect.internetprotocol.network.IpNetwork

internal class ClientAddresses(private val proxies: Set<IpNetwork>) {
    fun of(connection: IpAddress?, forwarded: List<String>): IpAddress? {
        if (connection == null || !isProxy(connection)) return connection
        val hops = forwarded.flatMap { line -> line.split(',') }
        var client: IpAddress = connection
        var index = hops.lastIndex
        while (index >= 0 && isProxy(client)) {
            client = addressOf(hops[index].trim()) ?: break
            index--
        }
        return client
    }

    private fun isProxy(address: IpAddress): Boolean {
        val found = plain(address).toKonnect()
        return proxies.any { network -> found in network }
    }

    private fun addressOf(hop: String): IpAddress? {
        val bracketed = hop.substringAfter('[', missingDelimiterValue = "")
        val host = bracketed.substringBefore(']').ifEmpty { hop }
        val bare = host.substringBefore(':').takeIf { host.count { char -> char == ':' } == 1 }
        return IpAddress.parseOrNull(bare ?: host)?.let(::plain)
    }

    private fun plain(address: IpAddress): IpAddress {
        val mapped = address.toKonnect() as? Ipv6Address
        return mapped?.toIpv4OrNull()?.let(IpAddress::of) ?: address
    }
}
