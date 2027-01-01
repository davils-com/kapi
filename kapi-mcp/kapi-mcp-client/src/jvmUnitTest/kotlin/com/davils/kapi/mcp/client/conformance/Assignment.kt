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

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.client.ConnectionMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal data class Assignment(
    val scenario: String,
    val address: String,
    val mode: ConnectionMode,
    val context: JsonObject,
) {
    val calls: List<JsonObject> = (context["toolCalls"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

    companion object {
        fun of(address: String): Assignment {
            val isStateless = System.getenv("MCP_CONFORMANCE_PROTOCOL_VERSION") == "2026-07-28"
            return Assignment(
                scenario = System.getenv("MCP_CONFORMANCE_SCENARIO").orEmpty(),
                address = address,
                mode = ConnectionMode.Stateless.takeIf { isStateless } ?: ConnectionMode.Handshake,
                context = schemaOf(System.getenv("MCP_CONFORMANCE_CONTEXT") ?: "{}"),
            )
        }
    }
}

internal fun Assignment.text(name: String): String? {
    val value = context[name] as? JsonPrimitive
    return value?.contentOrNull
}
