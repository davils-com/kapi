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
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.Root
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val PREFIX: String = "test_input_required_result_"

internal const val USER_NAME: String = "user_name"

private const val CAPITAL: String = "capital_question"

private const val ROOTS: String = "client_roots"

private const val CONFIRM: String = "confirm"

private const val GREETING: String = "greeting"

private const val FEW_TOKENS: Int = 50

private const val NAME: String = "name"

private const val COLOR: String = "color"

private const val FIRST: String = "step1"

private const val SECOND: String = "step2"

private const val ASKED: String = "asked"

private fun capitalQuestion(): InputRequest = samplingOf(key = CAPITAL, text = "What is the capital of France?")

internal fun askFor(key: String, message: String, field: String, type: String = "string"): InputRequest {
    val schema = """{"type":"object","properties":{"$field":{"type":"$type"}},"required":["$field"]}"""
    return InputRequest.Form(key = key, message = message, schema = schemaOf(schema))
}

internal fun fieldIn(context: CallContext, key: String, field: String): String? {
    val accepted = context.answers[key] as? InputAnswer.Accepted
    val value = accepted?.run { content[field] } as? JsonPrimitive
    return value?.contentOrNull
}

internal fun nameQuestion(): InputRequest = askFor(key = USER_NAME, message = "What is your name?", field = NAME)

internal fun ContributionBuilder.rounds() {
    round("elicitation") { context ->
        fieldIn(context = context, key = USER_NAME, field = NAME)?.let { name -> ToolResult.text("Hello, $name!") }
            ?: InputRequired(listOf(nameQuestion()))
    }
    round("sampling") { context ->
        saidIn(context, CAPITAL)?.let(ToolResult::text)
            ?: InputRequired(listOf(capitalQuestion()))
    }
    round("list_roots") { context ->
        foldersIn(context)?.let(ToolResult::text) ?: InputRequired(listOf(InputRequest.Roots(ROOTS)))
    }
    listOf("request_state", "tampered_state").forEach { name ->
        round(name) { context ->
            val confirmation = askFor(key = CONFIRM, message = "Please confirm", field = "ok", type = "boolean")
            val isKnown = context.state == JsonPrimitive(ASKED)
            val said = fieldIn(context = context, key = CONFIRM, field = "ok")
            ToolResult.text("state-ok").takeIf { isKnown && said != null }
                ?: InputRequired(
                    requests = listOf(confirmation),
                    state = JsonPrimitive(ASKED),
                )
        }
    }
    round("multiple_inputs", ::several)
    round("multi_round", ::stepped)
    round("capabilities") { context ->
        val questions = mapOf(
            InputKind.Form to nameQuestion(),
            InputKind.Sampling to capitalQuestion(),
        )
        InputRequired(questions.filterKeys(context.askable::contains).values.toList())
    }
}

private fun ContributionBuilder.round(name: String, reply: (CallContext) -> ToolReply) {
    tool(PREFIX + name) {
        description = "Asks before it answers"
        hints { isReadOnly = true }
        handle { call -> reply(call.context) }
    }
}

private fun several(context: CallContext): ToolReply {
    val questions = listOf(
        nameQuestion(),
        samplingOf(key = GREETING, text = "Generate a greeting", maxTokens = FEW_TOKENS),
        InputRequest.Roots(ROOTS),
    )
    val name = fieldIn(context = context, key = USER_NAME, field = NAME)
    val answers = listOfNotNull(name, saidIn(context, GREETING), foldersIn(context))
    return ToolResult.text(answers.joinToString()).takeIf { answers.size == questions.size }
        ?: InputRequired(questions, JsonPrimitive(ASKED))
}

private fun stepped(context: CallContext): ToolReply {
    val first = askFor(key = FIRST, message = "Step 1: What is your name?", field = NAME)
    val name = fieldIn(context = context, key = FIRST, field = NAME) ?: (context.state as? JsonPrimitive)?.contentOrNull
    val color = fieldIn(context = context, key = SECOND, field = COLOR)
    if (name == null) return InputRequired(listOf(first))
    val second = askFor(key = SECOND, message = "Step 2: What is your favorite color?", field = COLOR)
    return color?.let { found -> ToolResult.text("$name likes $found") }
        ?: InputRequired(listOf(second), JsonPrimitive(name))
}

private fun foldersIn(context: CallContext): String? {
    val told = context.answers[ROOTS] as? InputAnswer.Roots
    return told?.run { folders.joinToString(transform = Root::uri) }
}
