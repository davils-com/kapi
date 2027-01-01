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

package com.davils.kapi.mcp.server.fixture

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val SAYING_ADA: String = """{"action":"accept","content":{"name":"Ada"}}"""

private val state: JsonElement = JsonPrimitive("asked")

internal val asking: JsonObject =
    objectOf("""{"io.modelcontextprotocol/clientCapabilities":{"elicitation":{}}}""")

internal val unanswered: InputRequired = InputRequired(listOf(question), state)

internal fun linkOf(key: String): InputRequest =
    InputRequest.Link(key = key, message = "Visit", url = "https://example.com/$key")

internal fun nameIn(context: CallContext): String? = when (val answer = context.answers["name"]) {
    null -> null
    is InputAnswer.Accepted -> "Hello ${answer.content.text("name")}, ${context.state == state}"
    InputAnswer.Declined, InputAnswer.Cancelled -> "Hello nobody"
    is InputAnswer.Sampled, is InputAnswer.Roots -> null
}

internal fun answering(params: String, asked: JsonObject, answer: String = SAYING_ADA): String {
    val responses = """{"inputResponses":{"name":$answer}}"""
    val added = objectOf(responses) + ("requestState" to asked.getValue("requestState"))
    return JsonObject(objectOf(params) + added).toString()
}
