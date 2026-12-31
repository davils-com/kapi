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

import com.davils.kapi.mcp.client.Connection

internal const val ECHO: String = "echo"

internal const val MINUTE: Int = 60_000

internal const val DONE: String = """{"resultType":"complete","content":[{"type":"text","text":"done"}]}"""

internal const val READING: String = ""","annotations":{"readOnlyHint":true}"""

internal fun toolOf(name: String = ECHO, description: String = "Says it.", more: String = ""): String =
    """{"name":"$name","description":"$description","inputSchema":{"type":"object","properties":{""" +
        """"region":{"type":"string","x-mcp-header":"Region"},"text":{"type":"string"}}}$more}"""

internal fun toolsOf(vararg tools: String, timeToLive: Int = 0, next: String? = null): String {
    val cursor = next?.let { page -> ""","nextCursor":"$page"""" }.orEmpty()
    return """{"resultType":"complete","tools":[${tools.joinToString()}],"ttlMs":$timeToLive,""" +
        """"cacheScope":"private"$cursor}"""
}

internal suspend fun Connection.toolNames(): List<String> {
    val tools = tools().value()
    return tools.map { tool -> tool.definition.name }
}

internal suspend fun Connection.promptNames(): List<String> {
    val prompts = prompts().value()
    return prompts.map { prompt -> prompt.definition.name }
}
