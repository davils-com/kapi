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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.server.endpoint.ProtectedResource
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal object ResourceMetadata {
    fun operationOf(name: String, resource: ProtectedResource): Operation {
        val document = documentOf(resource).toString()
        val content = document.encodeToByteString()
        return Operation(name = name, method = "GET", path = ResourceUrl.metadataPathOf(resource.url)) {
            reply(HttpStatus.OK) { bytes(MediaType.Json, content) }
        }
    }

    private fun documentOf(resource: ProtectedResource): JsonObject = buildJsonObject {
        put("resource", JsonPrimitive(resource.url))
        put("authorization_servers", texts(resource.authorizationServers))
        if (resource.scopes.isNotEmpty()) put("scopes_supported", texts(resource.scopes))
        put("bearer_methods_supported", texts(listOf("header")))
        resource.name?.let { name -> put("resource_name", JsonPrimitive(name)) }
        resource.documentation?.let { link -> put("resource_documentation", JsonPrimitive(link)) }
    }

    private fun texts(values: Collection<String>): JsonArray = JsonArray(values.map(::JsonPrimitive))
}
