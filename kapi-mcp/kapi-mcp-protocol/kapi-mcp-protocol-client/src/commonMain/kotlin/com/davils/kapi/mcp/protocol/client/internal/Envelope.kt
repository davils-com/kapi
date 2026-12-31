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

package com.davils.kapi.mcp.protocol.client.internal

import com.davils.kapi.mcp.protocol.core.MethodAliases
import com.davils.kapi.mcp.protocol.core.json.ExactNumbers
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import io.modelcontextprotocol.kotlin.sdk.types.BaseRequestParams
import io.modelcontextprotocol.kotlin.sdk.types.CustomRequest
import io.modelcontextprotocol.kotlin.sdk.types.Method
import io.modelcontextprotocol.kotlin.sdk.types.RequestMeta
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val META: String = "_meta"

private const val PARAMS: String = "com.davils.kapi/params"

internal object Envelope {
    fun wrapped(method: String, params: JsonObject): CustomRequest {
        val meta = RequestMeta(JsonObject(mapOf(PARAMS to ExactNumbers.of(params))))
        return CustomRequest(Method.Custom(MethodAliases.aliasOf(method)), BaseRequestParams(meta))
    }

    fun unwrappedOrNull(request: Message.Request): Message.Request? {
        val added = metaOf(request.params)
        val params = added[PARAMS] as? JsonObject ?: return null
        val meta = metaOf(params) + (added - PARAMS)
        val completed = JsonObject(params + (META to JsonObject(meta)))
        val method = MethodAliases.methodOf(request.method)
        return Message.Request(request.id, method, completed.takeIf { meta.isNotEmpty() } ?: params)
    }

    private fun metaOf(params: JsonObject): Map<String, JsonElement> = (params[META] as? JsonObject).orEmpty()
}
