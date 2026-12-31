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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.protocol.core.MetaKeys
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Rule
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject

private const val NOTIFICATIONS: String = "notifications"

private const val RESOURCES: String = "resourceSubscriptions"

private const val TASKS: String = "taskIds"

/**
 * Writes and reads what a client subscribes to.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object SubscriptionJson {
    private val lists: Map<String, String> = mapOf(
        "toolsListChanged" to MethodNames.TOOLS_CHANGED,
        "promptsListChanged" to MethodNames.PROMPTS_CHANGED,
        "resourcesListChanged" to MethodNames.RESOURCES_CHANGED,
    )

    private val requestRules: List<Rule> = listOf(
        Rule("$NOTIFICATIONS must be an object") { params -> params[NOTIFICATIONS] is JsonObject },
    )

    private val rules: List<Rule> = lists.keys.map { name ->
        Rule.member(name = name, message = "must be true or false") { value -> flagOrNull(value) != null }
    } +
        listOf(RESOURCES, TASKS).map { name ->
            Rule.member(name = name, message = "must be a list of strings") { value -> textsOrNull(value) != null }
        }

    /**
     * Reads what a client subscribes to.
     *
     * @param params the parameters of `subscriptions/listen` or of its acknowledgement, which may come from an
     * attacker.
     * @return what it wants to be told, or what is wrong.
     * @since 2.3.0
     */
    public fun read(params: JsonObject): Outcome<SubscriptionFilter, ProtocolFailure> {
        val members = params[NOTIFICATIONS] as? JsonObject ?: JsonObject(emptyMap())
        val problem = Rule.problemOf(requestRules, params) ?: Rule.problemOf(rules, members)
        if (problem != null) return Outcome.Failure(ProtocolFailure.invalidParams(problem))
        val wanted = lists.filterKeys { name -> members[name]?.let(::flagOrNull) == true }
        val filter = SubscriptionFilter(
            lists = wanted.values.toSet(),
            resources = members[RESOURCES]?.let(::textsOrNull).orEmpty(),
            tasks = members[TASKS]?.let(::textsOrNull).orEmpty(),
        )
        return Outcome.Success(filter)
    }

    /**
     * Writes what a client subscribes to, or what of it a server agrees to.
     *
     * @param filter what it is.
     * @return the parameters of `subscriptions/listen` or of its acknowledgement.
     * @since 2.3.0
     */
    public fun write(filter: SubscriptionFilter): JsonObject = buildJsonObject {
        val members = buildJsonObject {
            lists.forEach { [name, method] -> if (method in filter.lists) put(name, JsonPrimitive(true)) }
            put(RESOURCES, filter.resources)
            put(TASKS, filter.tasks)
        }
        put(NOTIFICATIONS, members)
    }

    /**
     * Adds which subscription a message belongs to.
     *
     * @param members the parameters or the result.
     * @param id the id of the request that subscribed.
     * @return the parameters or the result with it.
     * @since 2.3.0
     */
    public fun stamped(members: JsonObject, id: JsonPrimitive): JsonObject {
        val meta = (members[Members.META] as? JsonObject).orEmpty()
        return JsonObject(members + (Members.META to JsonObject(meta + (MetaKeys.SUBSCRIPTION_ID to id))))
    }

    /**
     * Reads which subscription a message belongs to.
     *
     * @param params the parameters of the message, which may come from an attacker.
     * @return the id of the request that subscribed, or `null`.
     * @since 2.3.0
     */
    public fun idIn(params: JsonObject): JsonPrimitive? {
        val meta = params[Members.META] as? JsonObject
        return meta?.get(MetaKeys.SUBSCRIPTION_ID) as? JsonPrimitive
    }

    private fun JsonObjectBuilder.put(name: String, texts: List<String>) {
        if (texts.isNotEmpty()) put(name, JsonArray(texts.map(::JsonPrimitive)))
    }

    private fun flagOrNull(value: JsonElement): Boolean? =
        (value as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.booleanOrNull

    private fun textsOrNull(value: JsonElement): List<String>? {
        val entries = value as? JsonArray ?: return null
        return entries.mapNotNull { entry -> entry.textOrNull() }.takeIf { texts -> texts.size == entries.size }
    }
}
