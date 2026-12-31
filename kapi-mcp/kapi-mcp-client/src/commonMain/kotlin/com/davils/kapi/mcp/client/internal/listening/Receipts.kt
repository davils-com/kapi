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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.SubscriptionJson
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.getOrNull
import kotlinx.serialization.json.JsonObject
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update

internal class Receipts {
    private val expected: AtomicReference<List<Receipt>> = AtomicReference(emptyList())

    suspend fun <T> awaiting(
        filter: SubscriptionFilter,
        heard: (SubscriptionFilter) -> Unit,
        question: suspend () -> T,
    ): T {
        val receipt = Receipt(filter, heard)
        expected.update { known -> known + receipt }
        try {
            return question()
        } finally {
            expected.update { known -> known - receipt }
        }
    }

    fun sent(message: Message) {
        if (message !is Message.Request || message.method != MethodNames.LISTEN) return
        val filter = SubscriptionJson.read(message.params).getOrNull()
        val asked = expected.load().firstOrNull { receipt -> receipt.filter == filter && receipt.id == null }
        asked?.send(message.id)
    }

    fun arrived(params: JsonObject) {
        val id = SubscriptionJson.idIn(params)
        val receipt = expected.load().firstOrNull { receipt -> receipt.id == id } ?: return
        val granted = SubscriptionJson.read(params)
        granted.getOrNull()?.let(receipt.heard)
    }
}
