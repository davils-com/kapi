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

package com.davils.kapi.mcp.client.fixture

import kotlinx.coroutines.channels.ReceiveChannel

internal data class Served(
    val status: Int = 200,
    val body: String = "",
    val type: String? = "application/json",
    val headers: Map<String, String> = emptyMap(),
    val live: ReceiveChannel<String>? = null,
) {
    companion object {
        val TAKEN: Served = Served(status = 202)

        val MISSING: Served = Served(status = 404, body = "gone", type = "text/plain")

        fun stream(vararg events: String): Served =
            Served(body = events.joinToString("") { event -> "$event\n\n" }, type = "text/event-stream")

        fun live(events: ReceiveChannel<String>): Served = stream().copy(live = events)
    }
}
