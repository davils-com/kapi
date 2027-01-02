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

import com.davils.kapi.mcp.client.ConnectionLimits
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.protocol.core.json.ListPage
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration

private const val REPEATED: String = "The server names the same page of a list twice"

@OptIn(DavilsInternal::class)
internal data class Pages(
    val entries: List<JsonObject> = emptyList(),
    val timeToLive: Duration = Duration.INFINITE,
    val next: String? = null,
    val isDone: Boolean = false,
    val seen: Set<String> = emptySet(),
    val length: Long = 0,
)

@OptIn(DavilsInternal::class)
internal fun Pages.with(page: ListPage, limits: ConnectionLimits): Outcome<Pages, RemoteFailure> {
    if (page.next in seen) return Outcome.Failure(RemoteFailure.Malformed(REPEATED))
    var reached = length + (page.next?.length ?: 0)
    val fitting = page.entries.take(limits.maxEntries - entries.size).takeWhile { entry ->
        reached += JsonLengths.of(entry)
        reached <= limits.maxListLength
    }
    val all = entries + fitting
    val pages = Pages(
        entries = all,
        timeToLive = timeToLive.coerceAtMost(page.freshness.timeToLive),
        next = page.next,
        isDone = page.next == null || all.size == limits.maxEntries || reached > limits.maxListLength,
        seen = seen + listOfNotNull(page.next),
        length = reached,
    )
    return Outcome.Success(pages)
}
