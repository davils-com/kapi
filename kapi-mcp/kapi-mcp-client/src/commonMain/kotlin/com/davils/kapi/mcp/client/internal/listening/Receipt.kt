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

import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonPrimitive
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class Receipt(val filter: SubscriptionFilter, val heard: (SubscriptionFilter) -> Unit) {
    private val asked: AtomicReference<JsonPrimitive?> = AtomicReference(null)

    val id: JsonPrimitive? get() = asked.load()

    fun send(id: JsonPrimitive) {
        asked.store(id)
    }
}
