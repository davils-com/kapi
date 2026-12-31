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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kore.core.outcome.Outcome
import kotlin.time.ComparableTimeMark

internal class Stock<D : Any>(
    val entries: Map<String, D>,
    private val blocked: Set<String>,
    private val until: ComparableTimeMark?,
) {
    fun isFresh(): Boolean = until == null || until.hasNotPassedNow()

    fun knows(name: String): Boolean = name in entries || name in blocked

    fun find(name: String): Outcome<D, RemoteFailure> {
        val found = entries[name] ?: return Outcome.Failure(absenceOf(name))
        return Outcome.Success(found)
    }

    private fun absenceOf(name: String): RemoteFailure =
        RemoteFailure.Blocked(name).takeIf { name in blocked } ?: RemoteFailure.NotOffered(name)
}
