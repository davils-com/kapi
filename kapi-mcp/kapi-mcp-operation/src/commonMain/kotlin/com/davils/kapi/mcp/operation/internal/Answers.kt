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

package com.davils.kapi.mcp.operation.internal

import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.operation.OperationTool
import com.davils.kapi.mcp.operation.OperationsBuilder
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.io.bytestring.decodeToString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val RESULT: String = "result"

private const val LOCATION: String = "location"

private const val UNKNOWN: String = "an unknown type"

private const val STATUS_CLASS: Int = 100

private const val SUCCESS: Int = 2

private const val NOT_FOUND: Int = 404

private const val GONE: Int = 410

internal class Answers(private val settings: OperationsBuilder) {
    fun toolResultOf(tool: OperationTool, exchange: Exchange): ToolResult = when (exchange) {
        is Exchange.Failed -> ToolResult.failure(Failures.reasonOf(exchange.failure))
        is Exchange.Answered -> answered(tool, exchange)
    }

    fun resourceReplyOf(uri: String, exchange: Exchange): ResourceReply = when (exchange) {
        is Exchange.Failed -> throw OperationFailedException(Failures.reasonOf(exchange.failure))
        is Exchange.Answered -> resourceOf(uri, exchange)
    }

    private fun resourceOf(uri: String, answer: Exchange.Answered): ResourceReply {
        val isMissing = answer.status == NOT_FOUND || answer.status == GONE
        if (isMissing) return ResourceMissing
        if (!isSuccess(answer)) throw OperationFailedException(statusOf(answer))
        return ResourceResult(contentsOf(uri, answer))
    }

    private fun contentsOf(uri: String, answer: Exchange.Answered): ResourceContents {
        val type = answer.contentType?.toString()
        val isBinary = AnswerTypes.isBinary(answer.contentType)
        if (isBinary) return ResourceContents.Binary(uri = uri, bytes = answer.content, mediaType = type)
        return ResourceContents.Text(uri = uri, text = answer.content.decodeToString(), mediaType = type)
    }

    private fun answered(tool: OperationTool, answer: Exchange.Answered): ToolResult {
        val isEmpty = answer.content.size == 0
        if (!isSuccess(answer)) return refused(answer)
        return located(answer).takeIf { isEmpty } ?: shown(tool, answer)
    }

    private fun shown(tool: OperationTool, answer: Exchange.Answered): ToolResult {
        if (AnswerTypes.isJson(answer.contentType)) return structured(tool, answer)
        val type = answer.contentType?.toString() ?: UNKNOWN
        val described = "${statusOf(answer)} and ${answer.content.size} bytes of $type"
        val text = described.takeIf { AnswerTypes.isBinary(answer.contentType) }
        return ToolResult.text(text ?: answer.content.decodeToString())
    }

    private fun structured(tool: OperationTool, answer: Exchange.Answered): ToolResult {
        val type = answer.contentType?.toString()
        return when (val decoding = settings.codecs.decode(JsonElement.serializer(), answer.content, type)) {
            is Decoding.Failed -> ToolResult.failure("${statusOf(answer)} and content that is no valid JSON")
            is Decoding.Decoded -> resultOf(tool, decoding.value)
        }
    }

    private fun resultOf(tool: OperationTool, value: JsonElement): ToolResult {
        val wrapped = JsonObject(mapOf(RESULT to value)).takeIf { tool.isWrapped }
        val structured = wrapped ?: value as? JsonObject ?: return ToolResult.text(value.toString())
        return ToolResult.structured(structured)
    }

    private fun located(answer: Exchange.Answered): ToolResult {
        val location = answer.headers[LOCATION]
        val place = location?.let { found -> "; the result is at ${SafeText.text(found)}" }
        return ToolResult.text(statusOf(answer) + place.orEmpty())
    }

    private fun refused(answer: Exchange.Answered): ToolResult {
        val isText = answer.content.size > 0 && !AnswerTypes.isBinary(answer.contentType)
        val isShown = isText && settings.isFailureShown(answer.status)
        val shown = answer.content.takeIf { isShown }
        val content = shown?.decodeToString().orEmpty()
        val parts = listOf(statusOf(answer), content.take(settings.maxFailureLength)).filter(String::isNotEmpty)
        return ToolResult(content = parts.map { text -> Content.Text(text) }, isError = true)
    }

    private fun isSuccess(answer: Exchange.Answered): Boolean = answer.status / STATUS_CLASS == SUCCESS

    private fun statusOf(answer: Exchange.Answered): String = "The operation answered with the status ${answer.status}"
}
