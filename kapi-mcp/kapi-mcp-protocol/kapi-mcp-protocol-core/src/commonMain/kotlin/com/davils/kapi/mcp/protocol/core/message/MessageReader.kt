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

package com.davils.kapi.mcp.protocol.core.message

import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Rpc
import com.davils.kapi.mcp.protocol.core.internal.Rule
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull

private const val MAX_ID_LENGTH: Int = 256

private const val MAX_METHOD_LENGTH: Int = 256

/**
 * Reads the messages of JSON-RPC 2.0 before anything else sees them.
 *
 * @param codecs the codecs whose limits a message must keep.
 * @since 2.3.0
 */
@DavilsInternal
public class MessageReader(private val codecs: Codecs) {
    /**
     * Reads one message. Several at once are refused, as the newer versions of the protocol have none.
     *
     * @param text the message, which may come from an attacker.
     * @return the message, or the answer that says why it is none.
     * @since 2.3.0
     */
    public fun read(text: String): Outcome<Message, Message.Answer> = when (val tree = JsonTrees.read(codecs, text)) {
        is Decoding.Failed -> refused(JsonNull, ErrorCodes.PARSE, tree.reason)
        is Decoding.Decoded -> messageOf(tree.value)
    }

    private fun messageOf(tree: JsonElement): Outcome<Message, Message.Answer> {
        val members = tree as? JsonObject ?: return refused(JsonNull, ErrorCodes.INVALID_REQUEST, NO_OBJECT)
        val id = members[Rpc.ID]?.let(::idOrNull)
        val problem = Rule.problemOf(rules, members)
            ?: Rule.problemOf(answerRules, members).takeIf { Rpc.METHOD !in members }
        return problem?.let { found -> refused(id ?: JsonNull, ErrorCodes.INVALID_REQUEST, found) }
            ?: Outcome.Success(callOf(members, id) ?: Message.Answer(id ?: JsonNull, outcomeOf(members)))
    }

    private fun callOf(members: JsonObject, id: JsonPrimitive?): Message? {
        val method = members[Rpc.METHOD]?.textOrNull() ?: return null
        val params = members[Rpc.PARAMS] as? JsonObject ?: EMPTY
        return id?.let { found -> Message.Request(found, method, params) } ?: Message.Notification(method, params)
    }

    private fun outcomeOf(members: JsonObject): Outcome<JsonObject, ProtocolFailure> {
        val result = members[Rpc.RESULT] as? JsonObject
        return result?.let { found -> Outcome.Success(found) } ?: Outcome.Failure(
            failureOf(members.getValue(Rpc.ERROR)),
        )
    }

    private fun failureOf(error: JsonElement): ProtocolFailure {
        val members = error as JsonObject
        val code = codeOf(members) ?: ErrorCodes.INTERNAL
        return ProtocolFailure(code, members.getValue(Members.MESSAGE).jsonPrimitive.content, members[Rpc.DATA])
    }

    private fun refused(id: JsonPrimitive, code: Int, message: String): Outcome<Nothing, Message.Answer> =
        Outcome.Failure(Message.Answer(id, Outcome.Failure(ProtocolFailure(code, message))))

    /**
     * Knows the ids of messages.
     *
     * @since 2.3.0
     */
    public companion object {
        private const val NO_OBJECT: String = "A message is one JSON object"

        private const val ANSWER: String = "A message without ${Rpc.METHOD} needs either ${Rpc.RESULT} or ${Rpc.ERROR}"

        private const val NO_METHOD: String = "must be a string of 1 to $MAX_METHOD_LENGTH characters"

        private val EMPTY: JsonObject = JsonObject(emptyMap())

        private val rules: List<Rule> = listOf(
            Rule("${Rpc.PROTOCOL} must be \"${Rpc.PROTOCOL_VERSION}\"") { members ->
                members[Rpc.PROTOCOL]?.textOrNull() == Rpc.PROTOCOL_VERSION
            },
            Rule("${Rpc.ID} must be an integer or a string of at most $MAX_ID_LENGTH characters") { members ->
                val id = members[Rpc.ID]
                id == null || isId(id) || isUnread(members)
            },
            Rule.member(name = Rpc.METHOD, message = NO_METHOD) { method ->
                method.textOrNull()?.length in 1..MAX_METHOD_LENGTH
            },
            Rule.member(name = Rpc.PARAMS, message = "must be an object") { params -> params is JsonObject },
        )

        private val answerRules: List<Rule> = listOf(
            Rule(ANSWER) { members -> listOf(Rpc.RESULT, Rpc.ERROR).count(members::containsKey) == 1 },
            Rule("An answer needs ${Rpc.ID}") { members -> Rpc.ID in members },
            Rule.member(name = Rpc.RESULT, message = "must be an object") { result -> result is JsonObject },
            Rule.member(name = Rpc.ERROR, message = "must be an object with an integer and a string") { error ->
                error is JsonObject && codeOf(error) != null && error[Members.MESSAGE]?.textOrNull() != null
            },
        )

        /**
         * Returns [value] as the id of a message, in the one way of writing it that equals every other.
         *
         * @param value the value.
         * @return the id, or `null` if it is none.
         * @since 2.3.0
         */
        public fun idOrNull(value: JsonElement): JsonPrimitive? {
            val id = (value as? JsonPrimitive)?.takeIf(::isId) ?: return null
            return id.takeIf(JsonPrimitive::isString) ?: JsonPrimitive(id.long)
        }

        /**
         * Returns whether [value] can be the id of a request, or what a client recognizes progress by.
         *
         * @param value the value, which may come from an attacker.
         * @return `true` for an integer and for a string that is not too long.
         * @since 2.3.0
         */
        public fun isId(value: JsonElement): Boolean {
            val id = value as? JsonPrimitive ?: return false
            return (id.isString && id.content.length <= MAX_ID_LENGTH) || (!id.isString && id.longOrNull != null)
        }

        private fun isUnread(members: JsonObject): Boolean =
            members[Rpc.ID] is JsonNull && Rpc.ERROR in members && Rpc.METHOD !in members

        private fun codeOf(error: JsonObject): Int? =
            (error[Rpc.CODE] as? JsonPrimitive)?.takeIf { code -> !code.isString }?.intOrNull
    }
}
