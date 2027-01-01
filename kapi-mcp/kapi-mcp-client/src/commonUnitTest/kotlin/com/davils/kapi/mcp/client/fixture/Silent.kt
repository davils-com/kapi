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

import com.davils.kapi.mcp.client.LineReceiver
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class Silent(private val failure: () -> RemoteFailure?) : ServerLine {
    private val sent: MutableStateFlow<List<String>> = MutableStateFlow(emptyList())

    val methods: List<String> get() = sent.value

    override suspend fun open(receiver: LineReceiver): RemoteFailure? = null

    override suspend fun send(message: String): RemoteFailure? {
        val method = Asked(verb = LINE, url = "", body = message).method
        sent.update { known -> known + method }
        return failure()
    }

    override suspend fun close(): Unit = error("already closed")
}
