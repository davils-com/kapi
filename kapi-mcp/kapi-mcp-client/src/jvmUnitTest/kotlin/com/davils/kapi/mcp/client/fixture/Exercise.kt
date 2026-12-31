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
import com.davils.kapi.mcp.core.call.ProgressSink
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe

internal const val LATEST: String = "2025-11-25"

private suspend fun resourceOf(connection: Connection, uri: String): String {
    val result = connection.read(uri).value() as ResourceResult
    return (result.contents.single() as ResourceContents.Text).text
}

internal suspend fun Connection.said(tool: String, arguments: String): String {
    val result = call(tool, objectOf(arguments)).value() as ToolResult
    return (result.content.single() as Content.Text).text
}

internal suspend fun exercise(connection: Connection, version: String, number: String) {
    connection.open().value().protocolVersion shouldBe version
    connection.toolNames() shouldContainExactlyInAnyOrder listOf("t_echo", "t_count")
    listOf("""{"value":$number}""", """{"city":"Köln"}""").forEach { text ->
        connection.said(tool = "t_echo", arguments = text) shouldBe text
    }
    val reports = mutableListOf<String>()
    val context = callContext {
        onProgress(ProgressSink { done, total, message -> reports += "$done/${total ?: "?"} ${message.orEmpty()}" })
    }
    val counted = connection.call(name = "t_count", context = context).value() as ToolResult
    counted.structured shouldBe objectOf("""{"done":2}""")
    reports shouldBe listOf("1.0/2.0 half")

    val resources = connection.resources().value()
    resources.map { resource -> resource.definition.uri } shouldBe listOf(TODAY)
    val templates = connection.templates().value()
    templates.map { template -> template.definition.uriTemplate } shouldBe listOf(DAY)
    listOf(TODAY, "note://day/monday").map { uri -> resourceOf(connection, uri) } shouldBe listOf("Buy milk", "monday")
    connection.read("other://none").value() shouldBe ResourceMissing

    connection.promptNames() shouldBe listOf("t_greet")
    connection.render("t_greet", mapOf("name" to "Ada")).value() shouldBe
        PromptResult(listOf(PromptMessage.user("Hello Ada")))
}
