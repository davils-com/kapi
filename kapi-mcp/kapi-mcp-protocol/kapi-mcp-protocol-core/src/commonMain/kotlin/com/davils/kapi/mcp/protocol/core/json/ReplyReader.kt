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
import com.davils.kapi.mcp.protocol.core.internal.ContentReader
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Reads the answers of a foreign server, from the JSON of the protocol. An answer that is not one is refused as a
 * whole with the reason.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ReplyReader {
    /**
     * Reads the result of a tool.
     *
     * @param json the result.
     * @return the result, or why there is none.
     * @since 2.3.0
     */
    public fun tool(json: JsonObject): Outcome<ToolResult, String> = Reading.of {
        val structured = json["structuredContent"]
        val content = listIn(json, Members.CONTENT).map(ContentReader::content)
        val spelled = listOfNotNull(structured).filter { value -> value !is JsonObject }
        ToolResult(
            content = content.ifEmpty { spelled.map { value -> Content.Text(value.toString()) } },
            structured = structured as? JsonObject,
            isError = Reading.flagIn(json, "isError") == true,
            metadata = Reading.metadataIn(json),
        )
    }

    /**
     * Reads the contents of a resource.
     *
     * @param json the result.
     * @return the contents, or why there are none.
     * @since 2.3.0
     */
    public fun resource(json: JsonObject): Outcome<ResourceResult, String> = Reading.of {
        ResourceResult(listIn(json, "contents").map(ContentReader::contents))
    }

    /**
     * Reads a rendered prompt.
     *
     * @param json the result.
     * @return the messages, or why there are none.
     * @since 2.3.0
     */
    public fun prompt(json: JsonObject): Outcome<PromptResult, String> = Reading.of {
        PromptResult(listIn(json, "messages").map(::messageOf), Reading.textOrNull(json, Members.DESCRIPTION))
    }

    /**
     * Reads suggestions. More than the protocol allows are cut off.
     *
     * @param json the result.
     * @return the suggestions, or why there are none.
     * @since 2.3.0
     */
    public fun completion(json: JsonObject): Outcome<Completion, String> = Reading.of {
        val members = Reading.objectIn(json, "completion")
        val values = listIn(members, "values").mapNotNull { value -> value.textOrNull() }
        val first = Completion.of(values)
        val total = Reading.countIn(members, "total") ?: Long.MAX_VALUE
        Completion(
            values = first.values,
            total = total.toInt().takeIf { count -> count.toLong() == total },
            hasMore = first.hasMore || Reading.flagIn(members, "hasMore") == true,
        )
    }

    private fun messageOf(value: JsonElement): PromptMessage {
        val members = Reading.objectOf(value, Members.MESSAGE)
        val role = AnnotationsJson.audienceOrNull(Reading.textIn(members, "role"))
        val content = requireNotNull(members[Members.CONTENT]) { "${Members.CONTENT} is missing" }
        return PromptMessage(requireNotNull(role) { "role must be user or assistant" }, ContentReader.content(content))
    }

    private fun listIn(json: JsonObject, name: String): JsonArray =
        requireNotNull(json[name] as? JsonArray) { "$name must be a list" }
}
