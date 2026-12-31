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
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * A message of JSON-RPC 2.0. Immutable.
 *
 * @since 2.3.0
 */
@DavilsInternal
public sealed interface Message {
    /**
     * Returns the message as JSON.
     *
     * @return the object to send.
     * @since 2.3.0
     */
    public fun toJson(): JsonObject

    /**
     * A message that waits for an [Answer].
     *
     * @property id what the answer is recognized by, a string or an integer.
     * @property method what to do.
     * @property params the parameters, empty if the message has none.
     * @since 2.3.0
     */
    public class Request(
        public val id: JsonPrimitive,
        public val method: String,
        public val params: JsonObject,
    ) : Message {
        private val fields: List<Any?> get() = listOf(id, method, params)

        override fun toJson(): JsonObject = envelope(
            Rpc.ID to id,
            Rpc.METHOD to JsonPrimitive(method),
            Rpc.PARAMS to params,
        )

        override fun equals(other: Any?): Boolean = other is Request && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Request(${SafeText.quoted(method)})"
    }

    /**
     * A message that nobody answers.
     *
     * @property method what happened.
     * @property params the parameters, empty if the message has none.
     * @since 2.3.0
     */
    public class Notification(public val method: String, public val params: JsonObject) : Message {
        override fun toJson(): JsonObject = envelope(Rpc.METHOD to JsonPrimitive(method), Rpc.PARAMS to params)

        override fun equals(other: Any?): Boolean =
            other is Notification && method == other.method && params == other.params

        override fun hashCode(): Int = listOf(method, params).hashCode()

        override fun toString(): String = "Notification(${SafeText.quoted(method)})"
    }

    /**
     * The answer to a [Request].
     *
     * @property id the id of the request, or null in JSON if the request could not be read.
     * @property outcome the result, or why there is none.
     * @since 2.3.0
     */
    public class Answer(
        public val id: JsonPrimitive,
        public val outcome: Outcome<JsonObject, ProtocolFailure>,
    ) : Message {
        override fun toJson(): JsonObject = when (outcome) {
            is Outcome.Success -> envelope(Rpc.ID to id, Rpc.RESULT to outcome.value)
            is Outcome.Failure -> envelope(Rpc.ID to id, Rpc.ERROR to json(outcome.failure))
        }

        override fun equals(other: Any?): Boolean = other is Answer && id == other.id && outcome == other.outcome

        override fun hashCode(): Int = listOf(id, outcome).hashCode()

        override fun toString(): String = when (outcome) {
            is Outcome.Success -> "Answer()"
            is Outcome.Failure -> "Answer(${outcome.failure})"
        }

        private fun json(failure: ProtocolFailure): JsonObject = buildJsonObject {
            put(Rpc.CODE, JsonPrimitive(failure.code))
            put(Members.MESSAGE, JsonPrimitive(failure.message))
            failure.data?.let { data -> put(Rpc.DATA, data) }
        }
    }

    private companion object {
        fun envelope(vararg members: Pair<String, JsonElement>): JsonObject = buildJsonObject {
            put(Rpc.PROTOCOL, JsonPrimitive(Rpc.PROTOCOL_VERSION))
            members.forEach { [name, value] -> put(name, value) }
        }
    }
}
