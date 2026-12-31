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

import com.davils.kapi.mcp.client.event.ConnectionTopics
import com.davils.konfetti.core.EventBus
import com.davils.konfetti.core.eventBus
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val LONGEST: Duration = 20.seconds

internal suspend fun eventsOf(count: Int, block: suspend (EventBus) -> Unit): List<String> = coroutineScope {
    val bus = eventBus(this)
    bus.declare(ConnectionTopics.EVENTS)
    val topic = bus[ConnectionTopics.EVENTS]
    val heard = mutableListOf<String>()
    val collected = async {
        val events = topic.events().take(count)
        events.collect { envelope -> heard += envelope.payload.toString() }
    }
    while (!topic.hasConsumers) yield()
    block(bus)
    withTimeoutOrNull(LONGEST) { collected.await() } ?: collected.cancel()
    bus.close()
    heard.toList()
}
