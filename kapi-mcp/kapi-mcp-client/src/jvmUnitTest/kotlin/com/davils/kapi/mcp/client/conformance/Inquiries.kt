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
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.ToolCall
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

private const val ANSWER: String = "answer"

private const val TOKENS: Int = 100

private const val PERSON: String = """{
  "type": "object",
  "properties": {
    "username": { "type": "string", "description": "User's response" },
    "email": { "type": "string", "description": "User's email address" }
  },
  "required": ["username", "email"]
}"""

private const val DEFAULTS: String = """{
  "type": "object",
  "properties": {
    "name": { "type": "string", "default": "John Doe" },
    "age": { "type": "integer", "default": 30 },
    "score": { "type": "number", "default": 95.5 },
    "status": { "type": "string", "enum": ["active", "inactive", "pending"], "default": "active" },
    "verified": { "type": "boolean", "default": true }
  }
}"""

private const val CHOICES: String = """{
  "type": "object",
  "properties": {
    "untitledSingle": { "type": "string", "enum": ["option1", "option2", "option3"] },
    "titledSingle": {
      "type": "string",
      "oneOf": [
        { "const": "value1", "title": "First Option" },
        { "const": "value2", "title": "Second Option" },
        { "const": "value3", "title": "Third Option" }
      ]
    },
    "legacyEnum": {
      "type": "string",
      "enum": ["opt1", "opt2", "opt3"],
      "enumNames": ["Option One", "Option Two", "Option Three"]
    },
    "untitledMulti": { "type": "array", "items": { "type": "string", "enum": ["option1", "option2", "option3"] } },
    "titledMulti": {
      "type": "array",
      "items": {
        "anyOf": [
          { "const": "value1", "title": "First Choice" },
          { "const": "value2", "title": "Second Choice" },
          { "const": "value3", "title": "Third Choice" }
        ]
      }
    }
  }
}"""

internal fun textArgument(name: String): String =
    """{"type":"object","properties":{"$name":{"type":"string"}},"required":["$name"]}"""

internal fun samplingOf(key: String, text: String, maxTokens: Int = TOKENS): InputRequest =
    InputRequest.Sampling(key = key, messages = listOf(PromptMessage.user(text)), maxTokens = maxTokens)

internal fun saidIn(context: CallContext, key: String): String? {
    val sampled = context.answers[key] as? InputAnswer.Sampled
    return sampled?.run { content.filterIsInstance<Content.Text>().joinToString(transform = Content.Text::text) }
}

internal fun ContributionBuilder.inquiries() {
    tool("test_sampling") {
        description = "Asks the model of the client"
        input = schemaOf(textArgument("prompt"))
        hints { isReadOnly = true }
        handle { call ->
            val prompt = call.arguments.getValue("prompt")
            val question = samplingOf(key = ANSWER, text = prompt.jsonPrimitive.content)
            saidIn(call.context, ANSWER)?.let { said -> ToolResult.text("LLM response: $said") }
                ?: InputRequired(listOf(question))
        }
    }
    tool("test_missing_capability") {
        description = "Needs the model of the client"
        hints { isReadOnly = true }
        handle { InputRequired(listOf(samplingOf(key = ANSWER, text = "Hello"))) }
    }
    tool("test_elicitation") {
        description = "Asks the person what the arguments say"
        input = schemaOf(textArgument("message"))
        hints { isReadOnly = true }
        handle { call ->
            val message = call.arguments.getValue("message") as JsonPrimitive
            asking(call = call, message = message.content, schema = PERSON, label = "User response")
        }
    }
    val forms = mapOf(
        "test_elicitation_sep1034_defaults" to DEFAULTS,
        "test_elicitation_sep1330_enums" to CHOICES,
        "test_streaming_elicitation" to PERSON,
    )
    forms.forEach { [name, schema] ->
        tool(name) {
            description = "Asks the person with a form"
            hints { isReadOnly = true }
            handle { call ->
                asking(call = call, message = "Please fill in", schema = schema, label = "Elicitation completed")
            }
        }
    }
}

private fun asking(call: ToolCall, message: String, schema: String, label: String): ToolReply {
    val question = InputRequest.Form(key = ANSWER, message = message, schema = schemaOf(schema))
    val answer = call.context.answers[ANSWER] ?: return InputRequired(listOf(question))
    val said = when (answer) {
        is InputAnswer.Accepted -> "action=accept, content=${answer.content}"
        InputAnswer.Declined -> "action=decline"
        InputAnswer.Cancelled, is InputAnswer.Sampled, is InputAnswer.Roots -> "action=cancel"
    }
    return ToolResult.text("$label: $said")
}
