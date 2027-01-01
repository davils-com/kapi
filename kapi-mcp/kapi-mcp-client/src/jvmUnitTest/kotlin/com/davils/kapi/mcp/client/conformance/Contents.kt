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

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.reply.ToolResult
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64

private const val PIXEL: String =
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="

private const val SILENCE: String = "UklGRiYAAABXQVZFZm10IBAAAAABAAEAQB8AAAB9AAACABAAZGF0YQIAAAA="

private const val VOCABULARY: String = $$"""{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "$defs": {
    "address": {
      "$anchor": "addressDef",
      "type": "object",
      "properties": { "street": { "type": "string" }, "city": { "type": "string" } }
    }
  },
  "properties": {
    "name": { "type": "string" },
    "address": { "$ref": "#/$defs/address" },
    "contactMethod": { "type": "string", "enum": ["phone", "email"] },
    "phone": { "type": "string" },
    "email": { "type": "string" }
  },
  "allOf": [{ "anyOf": [{ "required": ["phone"] }, { "required": ["email"] }] }],
  "if": { "properties": { "contactMethod": { "const": "phone" } }, "required": ["contactMethod"] },
  "then": { "required": ["phone"] },
  "else": { "required": ["email"] },
  "additionalProperties": false
}"""

private const val ROUTED: String = """{
  "type": "object",
  "properties": { "region": { "type": "string", "x-mcp-header": "Region" }, "query": { "type": "string" } }
}"""

internal const val PNG: String = "image/png"

internal val pixel: ByteString = ByteString(Base64.decode(PIXEL))

internal fun schemaOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal fun ContributionBuilder.contents() {
    say("test_simple_text", Content.Text("This is a simple text response for testing."))
    say("test_image_content", Content.Image(pixel, PNG))
    say("test_audio_content", Content.Audio(ByteString(Base64.decode(SILENCE)), "audio/wav"))
    say("test_embedded_resource", embedded(uri = "test://embedded-resource", text = "This is an embedded resource."))
    say(
        "test_multiple_content_types",
        Content.Text("Multiple content types test:"),
        Content.Image(pixel, PNG),
        embedded(uri = "test://mixed-content", text = """{"test":"data"}""", mediaType = "application/json"),
    )
    tool("test_error_handling") {
        description = "Always fails"
        hints { isReadOnly = true }
        handle { ToolResult.failure("This tool intentionally returns an error for testing") }
    }
    schemas()
}

private fun ContributionBuilder.schemas() {
    val schemas = mapOf("json_schema_2020_12_tool" to VOCABULARY, "test_custom_header" to ROUTED)
    schemas.forEach { [name, schema] ->
        tool(name) {
            description = "Takes what its schema allows"
            input = schemaOf(schema)
            hints { isReadOnly = true }
            handle { call -> ToolResult.text(call.arguments.toString()) }
        }
    }
}

private fun ContributionBuilder.say(name: String, vararg parts: Content) {
    tool(name) {
        description = "Says the same every time"
        hints { isReadOnly = true }
        handle { ToolResult(parts.toList()) }
    }
}

private fun embedded(uri: String, text: String, mediaType: String = "text/plain"): Content =
    Content.Embedded(ResourceContents.Text(uri = uri, text = text, mediaType = mediaType))
