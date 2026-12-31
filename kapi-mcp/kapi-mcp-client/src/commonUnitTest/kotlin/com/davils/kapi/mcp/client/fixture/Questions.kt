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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.client.question.QuestionHandler
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.JsonObject

internal const val PAGE: String = "https://example.com/visit"

internal const val ELICIT: String = "elicitation/create"

internal const val ANSWERS: String = "inputResponses"

internal const val STATE: String = "requestState"

internal const val FORM: String =
    """{"method":"$ELICIT","params":{"message":"Who?","requestedSchema":{"type":"object","properties":{}}}}"""

internal const val LINK: String = """{"method":"$ELICIT","params":{"mode":"url","message":"Visit","url":"$PAGE"}}"""

internal const val ASKING_FORM: String = """"a":$FORM"""

internal const val ASKING_LINK: String = """"b":$LINK"""

internal val accepting: QuestionHandler = QuestionHandler { InputAnswer.Accepted(objectOf("""{"name":"Ada"}""")) }

internal val declining: QuestionHandler = QuestionHandler { InputAnswer.Declined }

internal fun asking(questions: String, state: String? = null): String {
    val back = state?.let { text -> ""","$STATE":"$text"""" }.orEmpty()
    return """{"resultType":"input_required","inputRequests":{$questions}$back}"""
}

internal fun Asked.answers(): JsonObject? = params[ANSWERS] as? JsonObject

internal fun Asked.abilities(): JsonObject? {
    val meta = params["_meta"] as? JsonObject
    return meta?.get("io.modelcontextprotocol/clientCapabilities") as? JsonObject
}

internal fun ToolReply.result(): ToolResult = shouldBeInstanceOf<ToolResult>()
