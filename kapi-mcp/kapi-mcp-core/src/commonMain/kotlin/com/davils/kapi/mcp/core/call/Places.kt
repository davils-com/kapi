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

package com.davils.kapi.mcp.core.call

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.principal.Principal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/**
 * Shares a number of places among callers, so that none of them takes the places of the others.
 *
 * Internal to kapi: the catalog counts its calls with it and the server its tasks and its listeners. Safe to use from
 * any thread.
 *
 * @param total how many places there are.
 * @param perPrincipal how many of them one principal takes. Callers nobody authenticated only share [total].
 * @since 2.3.0
 */
@DavilsInternal
public class Places(private val total: Int, private val perPrincipal: Int) {
    private val taken: MutableStateFlow<Map<List<List<String?>>, Int>> = MutableStateFlow(emptyMap())

    /**
     * Takes a place for [principal] if there is one. It never waits.
     *
     * @param principal who takes it, or `null` for a caller nobody authenticated.
     * @return whether there was a place, which has to be given back with [leave].
     * @since 2.3.0
     */
    public fun take(principal: Principal?): Boolean {
        val identity = Identities.of(principal)
        val before = taken.getAndUpdate { places ->
            places.takeUnless { hasRoom(places, identity) } ?: (places + (identity to placesOf(places, identity) + 1))
        }
        return hasRoom(before, identity)
    }

    /**
     * Gives back a place [principal] took.
     *
     * @param principal who took it, or `null` for a caller nobody authenticated.
     * @since 2.3.0
     */
    public fun leave(principal: Principal?) {
        val identity = Identities.of(principal)
        taken.update { places ->
            val left = placesOf(places, identity) - 1
            (places - listOf(identity)).takeIf { left == 0 } ?: (places + (identity to left))
        }
    }

    private fun hasRoom(places: Map<List<List<String?>>, Int>, identity: List<List<String?>>): Boolean {
        val isOwnFull = identity.isNotEmpty() && placesOf(places, identity) >= perPrincipal
        return !isOwnFull && places.values.sum() < total
    }

    private fun placesOf(places: Map<List<List<String?>>, Int>, identity: List<List<String?>>): Int =
        places[identity] ?: 0
}
