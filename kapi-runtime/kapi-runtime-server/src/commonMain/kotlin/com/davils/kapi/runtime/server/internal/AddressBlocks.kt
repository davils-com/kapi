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

private const val NETWORK_BYTES: Int = 8

private const val ADDRESS_BYTES: Int = 16

private const val MAPPED: String = "::ffff:"

internal object AddressBlocks {
    fun of(address: IpAddress): String {
        val text = address.toString()
        val isMapped = text.startsWith(MAPPED) && '.' in text
        if (address.isIpv4 || isMapped) return text.removePrefix(MAPPED)
        val network = address.toByteArray().copyOf(NETWORK_BYTES)
        val block = IpAddress.fromByteArrayOrNull(network.copyOf(ADDRESS_BYTES)) ?: address
        return "$block/64"
    }
}
