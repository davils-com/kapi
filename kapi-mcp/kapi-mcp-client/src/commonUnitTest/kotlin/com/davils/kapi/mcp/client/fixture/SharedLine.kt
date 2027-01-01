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

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.ConnectionSettingsBuilder
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.client.internal.listening.SharedStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class SharedLine(private val scope: CoroutineScope) {
    private val endings: MutableList<CompletableDeferred<Setback>> = mutableListOf()

    val began: MutableStateFlow<Int> = MutableStateFlow(0)

    val left: MutableStateFlow<Int> = MutableStateFlow(0)

    val stream: SharedStream = SharedStream(settings()) { opened ->
        val ending = CompletableDeferred<Setback>()
        endings += ending
        began.update { count -> count + 1 }
        opened()
        try {
            ending.await()
        } finally {
            left.update { count -> count + 1 }
        }
    }

    suspend fun listener(): Deferred<Setback> {
        val opened = CompletableDeferred<Unit>()
        val listening = scope.async { stream.hear { opened.complete(Unit) } }
        opened.await()
        return listening
    }

    fun end(setback: Setback) {
        endings.last().complete(setback)
    }

    companion object {
        fun settings(): ConnectionSettings {
            val builder = ConnectionSettingsBuilder(SERVER, null)
            builder.listening { hurry() }
            return builder.build()
        }
    }
}
