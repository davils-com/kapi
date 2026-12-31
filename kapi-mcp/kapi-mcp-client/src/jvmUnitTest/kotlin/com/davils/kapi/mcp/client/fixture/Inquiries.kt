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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.serverProfile
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

internal const val ASK: String = "ask"

internal const val LATE: String = "late"

private const val KEY: String = "who"

private const val SCHEMA: String = """{"type":"object","properties":{"name":{"type":"string"}}}"""

internal val patient: ServerProfile = serverProfile(name = "own", version = "1") {
    tasks {
        after = 20.milliseconds
        pollInterval = 10.milliseconds
    }
}

internal fun inquiries(): Contribution = contribution(SPACE) {
    tool(ASK) {
        hints { isReadOnly = true }
        handle(::greeting)
    }
    tool(LATE) {
        hints { isReadOnly = true }
        handle { call ->
            delay(100.milliseconds)
            greeting(call)
        }
    }
}

private fun greeting(call: ToolCall): ToolReply {
    val answer = call.context.answers[KEY] as? InputAnswer.Accepted
    val question = InputRequest.Form(key = KEY, message = "Who are you?", schema = objectOf(SCHEMA))
    return answer?.let { found -> ToolResult.text("Hello ${textIn(found.content, "name").orEmpty()}") }
        ?: InputRequired(listOf(question))
}
