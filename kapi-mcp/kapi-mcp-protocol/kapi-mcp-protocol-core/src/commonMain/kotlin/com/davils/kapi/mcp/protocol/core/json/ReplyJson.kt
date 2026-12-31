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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.protocol.core.internal.AnnotationsJson
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.filled
import com.davils.kapi.mcp.protocol.core.internal.flag
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Writes the answers of a catalog as results of the Model Context Protocol.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ReplyJson {
    /**
     * Writes the result of a tool. A structured one without content gets its JSON as a text, for clients that read
     * only that.
     *
     * @param result the result.
     * @return the result as JSON.
     * @since 2.3.0
     */
    public fun tool(result: ToolResult): JsonObject = buildJsonObject {
        val content = result.content.ifEmpty { listOfNotNull(result.structured?.let(::spelled)) }
        put(Members.CONTENT, JsonArray(content.map(ContentJson::write)))
        result.structured?.let { value -> put("structuredContent", value) }
        flag("isError", result.isError)
        filled(Members.META, result.metadata)
    }

    /**
     * Writes the contents of a resource.
     *
     * @param result the contents.
     * @return the result as JSON.
     * @since 2.3.0
     */
    public fun resource(result: ResourceResult): JsonObject = buildJsonObject {
        put("contents", JsonArray(result.contents.map(ContentJson::write)))
    }

    /**
     * Writes a rendered prompt.
     *
     * @param result the messages.
     * @return the result as JSON.
     * @since 2.3.0
     */
    public fun prompt(result: PromptResult): JsonObject = buildJsonObject {
        text(name = Members.DESCRIPTION, value = result.description)
        put("messages", JsonArray(result.messages.map(::json)))
    }

    /**
     * Writes the suggestions for an argument.
     *
     * @param completion the suggestions.
     * @return the result as JSON.
     * @since 2.3.0
     */
    public fun completion(completion: Completion): JsonObject = buildJsonObject {
        val suggestions = buildJsonObject {
            put("values", JsonArray(completion.values.map(::JsonPrimitive)))
            completion.total?.let { total -> put("total", JsonPrimitive(total)) }
            flag("hasMore", completion.hasMore)
        }
        put("completion", suggestions)
    }

    private fun spelled(value: JsonObject): Content = Content.Text(value.toString())

    private fun json(message: PromptMessage): JsonObject = buildJsonObject {
        text(name = "role", value = AnnotationsJson.nameOf(message.role))
        put(Members.CONTENT, ContentJson.write(message.content))
    }
}
