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

package com.davils.kapi.mcp.protocol.core

import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.protocol.core.internal.Depth
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Rule
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kapi.mcp.protocol.core.json.LogJson
import com.davils.kapi.mcp.protocol.core.message.MessageReader
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a request says about itself in `_meta`. Immutable.
 *
 * @since 2.3.0
 */
@DavilsInternal
public class RequestMeta private constructor(meta: JsonObject) {
    /**
     * The version of the protocol the request speaks, or `null` in a version with a handshake.
     *
     * @since 2.3.0
     */
    public val version: String? = meta[MetaKeys.PROTOCOL_VERSION]?.textOrNull()

    /**
     * How the client introduces itself, or `null`.
     *
     * @since 2.3.0
     */
    public val client: Party? = meta[MetaKeys.CLIENT_INFO]?.let(Party::ofOrNull)

    /**
     * What the client can do, or `null` if the request does not say so.
     *
     * @since 2.3.0
     */
    public val capabilities: JsonObject? = meta[MetaKeys.CLIENT_CAPABILITIES] as? JsonObject

    /**
     * What the client recognizes the progress of the request by, or `null` if it wants none.
     *
     * @since 2.3.0
     */
    public val progressToken: JsonPrimitive? = meta[MetaKeys.PROGRESS] as? JsonPrimitive

    /**
     * The lowest level of what the server says about the request that the client wants to hear, or `null` for nothing.
     *
     * @since 2.3.0
     */
    public val logLevel: LogLevel? = levelOf(meta[MetaKeys.LOG_LEVEL])

    /**
     * How many servers the call has passed through before; at most one more than a call may pass through.
     *
     * @since 2.3.0
     */
    public val depth: Int = Depth.of(meta[MetaKeys.DEPTH])

    /**
     * Every member the protocol does not define.
     *
     * @since 2.3.0
     */
    public val metadata: JsonObject = JsonObject(meta.filterKeys(::isForeign))

    override fun toString(): String = "RequestMeta(version=${version ?: "none"})"

    /**
     * Reads what requests say about themselves.
     *
     * @since 2.3.0
     */
    public companion object {
        private val EMPTY: JsonObject = JsonObject(emptyMap())

        private val own: Set<String> = setOf(MetaKeys.PROGRESS, MetaKeys.DEPTH)

        private val paramRules: List<Rule> = listOf(
            Rule.member(name = Members.META, message = "must be an object") { meta -> meta is JsonObject },
        )

        private val rules: List<Rule> = listOf(
            Rule.member(
                name = MetaKeys.PROTOCOL_VERSION,
                message = "must be a string",
            ) { version -> version.textOrNull() != null },
            Rule.member(
                name = MetaKeys.CLIENT_INFO,
                message = "must be an object with a short name and version",
            ) { client ->
                Party.ofOrNull(client) != null
            },
            Rule.member(
                name = MetaKeys.CLIENT_CAPABILITIES,
                message = "must be an object",
            ) { value -> value is JsonObject },
            Rule.member(
                name = MetaKeys.PROGRESS,
                message = "must be a string or an integer",
                isValid = MessageReader::isId,
            ),
            Rule.member(
                name = MetaKeys.LOG_LEVEL,
                message = "must be a level the protocol has",
            ) { level -> levelOf(level) != null },
        )

        /**
         * Reads what a request says about itself.
         *
         * @param params the parameters of the request, which may come from an attacker.
         * @return what it says, or why it cannot be read.
         * @since 2.3.0
         */
        public fun of(params: JsonObject): Outcome<RequestMeta, ProtocolFailure> {
            val meta = params[Members.META] as? JsonObject ?: EMPTY
            val problem = Rule.problemOf(paramRules, params) ?: Rule.problemOf(rules, meta)
            return problem?.let { message -> Outcome.Failure(ProtocolFailure.invalidParams(message)) }
                ?: Outcome.Success(RequestMeta(meta))
        }

        private fun levelOf(value: JsonElement?): LogLevel? = LogJson.levelOrNull(value?.textOrNull())

        private fun isForeign(name: String): Boolean = !name.startsWith(MetaKeys.PREFIX) && name !in own
    }
}
