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

package com.davils.kapi.mcp.server.fixture

import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation

internal class Waiting {
    val started: CompletableDeferred<Unit> = CompletableDeferred()

    val cancelled: CompletableDeferred<Unit> = CompletableDeferred()

    val released: CompletableDeferred<Unit> = CompletableDeferred()

    suspend fun run(): ToolReply {
        started.complete(Unit)
        try {
            released.await()
        } finally {
            cancelled.complete(Unit)
        }
        return ToolResult.text("waited")
    }

    suspend fun forever(): ToolReply {
        started.complete(Unit)
        awaitCancellation()
    }

    suspend fun awaitEnd() {
        if (started.isCompleted) cancelled.await()
    }
}
