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

package com.davils.kapi.mcp.protocol.core.request

import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Rule
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.MessageReader
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

private const val ARGUMENTS: String = "arguments"

private const val ARGUMENT: String = "argument"

private const val CURSOR: String = "cursor"

private const val CONTEXT: String = "context"

private const val REFERENCE: String = "ref"

private const val VALUE: String = "value"

private const val TASK_ID: String = "taskId"

private const val TEXT_NEEDED: String = "must be a string"

private const val OBJECT_NEEDED: String = "must be an object"

private const val TEXTS_NEEDED: String = "must be an object of strings"

/**
 * Reads the parameters of the requests a client sends.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ParamsReader {
    private val EMPTY: JsonObject = JsonObject(emptyMap())

    private val targets: Map<String?, (JsonObject) -> CompletionTarget?> = mapOf(
        "ref/prompt" to { reference -> reference[Members.NAME]?.textOrNull()?.let(CompletionTarget::Prompt) },
        "ref/resource" to { reference -> reference[Members.URI]?.textOrNull()?.let(CompletionTarget::Template) },
    )

    private val named: Rule = required(Members.NAME)

    private val toolRules: List<Rule> =
        listOf(named, Rule.member(name = ARGUMENTS, message = OBJECT_NEEDED) { value -> value is JsonObject })

    private val promptRules: List<Rule> =
        listOf(named, Rule.member(name = ARGUMENTS, message = TEXTS_NEEDED, isValid = ::isTexts))

    private val resourceRules: List<Rule> = listOf(required(Members.URI))

    private val taskRules: List<Rule> = listOf(required(TASK_ID))

    private val listRules: List<Rule> =
        listOf(Rule.member(name = CURSOR, message = TEXT_NEEDED) { value -> value.textOrNull() != null })

    private val completionRules: List<Rule> = listOf(
        Rule("$REFERENCE must be a reference to a prompt or a template") { members -> targetOf(members) != null },
        Rule("$ARGUMENT must be an object with a name and a value") { members ->
            val argument = members[ARGUMENT] as? JsonObject
            argument?.get(Members.NAME)?.textOrNull() != null && argument[VALUE]?.textOrNull() != null
        },
        Rule.member(name = CONTEXT, message = "must be an object with arguments") { value ->
            (value as? JsonObject)?.let { context -> context[ARGUMENTS]?.let(::isTexts) != false } ?: false
        },
    )

    /**
     * Reads `tools/call`.
     *
     * @param params the parameters.
     * @return what is called, or what is wrong.
     * @since 2.3.0
     */
    public fun tool(params: JsonObject): Outcome<ToolParams, ProtocolFailure> = checked(toolRules, params) {
        ToolParams(textOf(params, Members.NAME), params[ARGUMENTS] as? JsonObject ?: EMPTY)
    }

    /**
     * Reads `prompts/get`.
     *
     * @param params the parameters.
     * @return what is rendered, or what is wrong.
     * @since 2.3.0
     */
    public fun prompt(params: JsonObject): Outcome<PromptParams, ProtocolFailure> = checked(promptRules, params) {
        PromptParams(textOf(params, Members.NAME), textsOf(params[ARGUMENTS]))
    }

    /**
     * Reads the URI of `resources/read` and of a subscription.
     *
     * @param params the parameters.
     * @return the URI, or what is wrong.
     * @since 2.3.0
     */
    public fun uri(params: JsonObject): Outcome<String, ProtocolFailure> =
        checked(resourceRules, params) { textOf(params, Members.URI) }

    /**
     * Reads which task a request is about.
     *
     * @param params the parameters, which may come from an attacker.
     * @return the id of the task, or what is wrong.
     * @since 2.3.0
     */
    public fun task(params: JsonObject): Outcome<String, ProtocolFailure> =
        checked(taskRules, params) { textOf(params, TASK_ID) }

    /**
     * Reads which request a message ends.
     *
     * @param message the message.
     * @return the id of the request, or `null` if the message is no `notifications/cancelled` or names none.
     * @since 2.3.0
     */
    public fun cancelledBy(message: Message): JsonPrimitive? {
        val isCancelling = message is Message.Notification && message.method == MethodNames.CANCELLED
        if (!isCancelling) return null
        return message.params["requestId"]?.let(MessageReader::idOrNull)
    }

    /**
     * Reads where a list goes on.
     *
     * @param params the parameters.
     * @return the cursor, `null` for the start of the list, or what is wrong.
     * @since 2.3.0
     */
    public fun cursor(params: JsonObject): Outcome<String?, ProtocolFailure> =
        checked(listRules, params) { params[CURSOR]?.textOrNull() }

    /**
     * Reads `completion/complete`.
     *
     * @param params the parameters.
     * @return what is being filled in, or what is wrong.
     * @since 2.3.0
     */
    public fun completion(params: JsonObject): Outcome<CompletionQuery, ProtocolFailure> {
        val target = targetOf(params) ?: CompletionTarget.Prompt("")
        val argument = params[ARGUMENT] as? JsonObject ?: EMPTY
        val context = params[CONTEXT] as? JsonObject ?: EMPTY
        return checked(completionRules, params) {
            CompletionQuery(
                target = target,
                argument = textOf(argument, Members.NAME),
                value = textOf(argument, VALUE),
                resolved = textsOf(context[ARGUMENTS]),
            )
        }
    }

    private fun required(name: String): Rule =
        Rule("$name $TEXT_NEEDED") { members -> members[name]?.textOrNull() != null }

    private fun targetOf(params: JsonObject): CompletionTarget? {
        val reference = params[REFERENCE] as? JsonObject ?: return null
        return targets[reference[Members.TYPE]?.textOrNull()]?.invoke(reference)
    }

    private fun isTexts(value: JsonElement): Boolean =
        value is JsonObject && value.values.all { member -> member.textOrNull() != null }

    private fun textOf(members: JsonObject, name: String): String = members.getValue(name).jsonPrimitive.content

    private fun textsOf(value: JsonElement?): Map<String, String> =
        (value as? JsonObject).orEmpty().mapValues { [_, member] -> member.jsonPrimitive.content }

    private fun <T> checked(rules: List<Rule>, params: JsonObject, read: () -> T): Outcome<T, ProtocolFailure> {
        val problem = Rule.problemOf(rules, params) ?: return Outcome.Success(read())
        return Outcome.Failure(ProtocolFailure.invalidParams(problem))
    }
}
