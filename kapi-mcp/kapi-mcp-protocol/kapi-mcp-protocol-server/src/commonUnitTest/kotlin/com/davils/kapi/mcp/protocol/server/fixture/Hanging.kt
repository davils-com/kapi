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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.server.fixture

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.server.ClientLine
import com.davils.kapi.mcp.protocol.server.Service
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.serialization.json.JsonObject

internal class Hanging : Service {
    val started: CompletableDeferred<Unit> = CompletableDeferred()

    val ended: CompletableDeferred<Unit> = CompletableDeferred()

    override suspend fun serve(request: Message.Request, client: ClientLine): Outcome<JsonObject, ProtocolFailure> {
        started.complete(Unit)
        try {
            awaitCancellation()
        } finally {
            ended.complete(Unit)
        }
    }
}
