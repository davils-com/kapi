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

package com.davils.kapi.mcp.testing.internal

import com.davils.kapi.mcp.testing.server.FakeAnswer
import com.davils.kapi.mcp.testing.server.FakeRequest
import com.davils.kapi.mcp.testing.server.FakeServer
import com.davils.kapi.mcp.testing.server.FakeServerBuilder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object Introductions {
    fun of(builder: FakeServerBuilder): Map<String, suspend (FakeRequest) -> FakeAnswer> {
        val isStateless = builder.protocolVersion == FakeServer.STATELESS
        val method = "server/discover".takeIf { isStateless } ?: "initialize"
        val introduction = discovered(builder).takeIf { isStateless } ?: greeted(builder)
        val said = introduction + told(builder)
        return mapOf(method to { _ -> FakeAnswer.Result(JsonObject(said)) })
    }

    private fun discovered(builder: FakeServerBuilder): Map<String, JsonElement> = mapOf(
        "resultType" to JsonPrimitive("complete"),
        "supportedVersions" to JsonArray(listOf(JsonPrimitive(builder.protocolVersion))),
        "capabilities" to builder.capabilities,
        "_meta" to JsonObject(mapOf("io.modelcontextprotocol/serverInfo" to partyOf(builder))),
    )

    private fun greeted(builder: FakeServerBuilder): Map<String, JsonElement> = mapOf(
        "protocolVersion" to JsonPrimitive(builder.protocolVersion),
        "capabilities" to builder.capabilities,
        "serverInfo" to partyOf(builder),
    )

    private fun partyOf(builder: FakeServerBuilder): JsonObject =
        JsonObject(mapOf("name" to JsonPrimitive(builder.name), "version" to JsonPrimitive(builder.version)))

    private fun told(builder: FakeServerBuilder): Map<String, JsonElement> {
        val instructions = builder.instructions ?: return emptyMap()
        return mapOf("instructions" to JsonPrimitive(instructions))
    }
}
