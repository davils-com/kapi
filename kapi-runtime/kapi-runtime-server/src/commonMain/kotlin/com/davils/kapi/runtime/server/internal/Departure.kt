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

import io.ktor.server.application.ApplicationCall
import io.ktor.server.http.HttpRequestCloseHandlerKey
import io.ktor.util.AttributeKey
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val LONGEST_WAIT: Duration = 1.seconds

internal class Departure(private val disconnect: () -> Boolean = { false }) {
    private val left: CompletableJob = Job()

    val hasLeft: Boolean get() = left.isCompleted

    suspend fun awaited() {
        left.join()
    }

    suspend fun enforced() {
        if (!disconnect()) return
        withTimeoutOrNull(LONGEST_WAIT) { left.join() }
    }

    fun leave() {
        left.complete()
    }

    companion object {
        private val KEY: AttributeKey<Departure> = AttributeKey("kapi.departure")

        fun of(call: ApplicationCall): Departure = call.attributes.computeIfAbsent(KEY) { watched(call) }

        @OptIn(InternalAPI::class)
        private fun watched(call: ApplicationCall): Departure {
            val departure = Departure { disconnect(call) }
            val earlier = call.attributes.getOrNull(HttpRequestCloseHandlerKey)
            call.attributes.put(HttpRequestCloseHandlerKey) {
                departure.leave()
                earlier?.invoke()
            }
            return departure
        }
    }
}
