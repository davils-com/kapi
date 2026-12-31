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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.internal.listening.Receipts
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

internal class NotingCarrier(
    private val carrier: Carrier,
    private val receipts: Receipts,
    private val patience: Duration,
) : Carrier by carrier {
    override suspend fun send(message: Message): Setback? {
        receipts.sent(message)
        if (!isFarewell(message)) return carrier.send(message)
        return withTimeoutOrNull(patience) { carrier.send(message) }
    }

    private fun isFarewell(message: Message): Boolean =
        message is Message.Notification && message.method == MethodNames.CANCELLED
}
