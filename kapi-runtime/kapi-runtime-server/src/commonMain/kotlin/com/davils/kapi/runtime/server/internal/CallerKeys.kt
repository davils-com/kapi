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

import com.davils.kapi.runtime.server.operation.RateLimitKey
import com.davils.kapi.runtime.server.request.Request

private const val ANONYMOUS: String = "anonymous"

private const val PRINCIPAL: String = "principal:"

private const val ADDRESS: String = "address:"

private const val ABSENT: String = "null:null;"

internal object CallerKeys {
    fun keyOf(key: RateLimitKey, request: Request): String = when (key) {
        RateLimitKey.Caller -> principalOf(request) ?: addressOf(request)
        RateLimitKey.Principal -> principalOf(request) ?: ANONYMOUS
        RateLimitKey.Address -> addressOf(request)
    }

    fun addressOf(request: Request): String {
        val address = request.peer.clientAddress ?: return ANONYMOUS
        return ADDRESS + AddressBlocks.of(address)
    }

    private fun principalOf(request: Request): String? {
        val callers = request.principals.values.ifEmpty { listOfNotNull(request.principal) }
        val parts = callers.flatMap { caller -> listOf(caller.kind.name, caller.tenant, caller.id) }
        val key = parts.joinToString("") { part -> part?.let { text -> "${text.length}:$text;" } ?: ABSENT }
        return key.takeIf { callers.isNotEmpty() }?.let { found -> PRINCIPAL + found }
    }
}
