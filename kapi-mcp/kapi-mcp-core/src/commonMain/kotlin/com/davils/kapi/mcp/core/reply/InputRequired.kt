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

package com.davils.kapi.mcp.core.reply

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import kotlinx.serialization.json.JsonElement

/**
 * A reply that asks the person at the client something before the call can be answered.
 *
 * The call ends with this reply. Once the client has the answers it calls again with the same arguments, and the
 * handler runs from its start with [com.davils.kapi.mcp.core.call.CallContext.answers] and
 * [com.davils.kapi.mcp.core.call.CallContext.state]. A handler therefore asks before it changes anything. A server
 * whose client speaks an older version of the protocol asks over the open connection instead and calls the handler the
 * same way. Immutable.
 *
 * @param requests the questions, 1 to [ContributionLimits.MAX_QUESTIONS] with different keys.
 * @property state what the handler wants back with the answers, or `null`. It may travel through the
 * client; a server of kapi encrypts it, so that nobody there reads or changes it.
 * @throws IllegalArgumentException if [requests] is empty, holds too many questions or a key twice, or if [state] is
 * larger than the limits.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class InputRequired(requests: List<InputRequest>, public val state: JsonElement? = null) :
    ToolReply,
    ResourceReply,
    PromptReply {
    /**
     * The questions.
     *
     * @since 2.3.0
     */
    public val requests: List<InputRequest> = requests.immutableList()

    init {
        val count = this.requests.size
        require(count in 1..ContributionLimits.MAX_QUESTIONS) {
            "A reply asks 1 to ${ContributionLimits.MAX_QUESTIONS} questions, but was $count"
        }
        val keys = this.requests.map(InputRequest::key)
        require(keys.toSet().size == count) { "The questions of a reply need different keys" }
        require(state == null || JsonSize.isWithinLimits(state)) { "The state of a reply is larger than allowed" }
    }

    /**
     * Compares the questions and the state.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same reply.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean =
        other is InputRequired && requests == other.requests && state == other.state

    /**
     * Returns the hash code of the reply.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = listOf(requests, state).hashCode()

    /**
     * Shows the keys of the questions, never the state.
     *
     * @return the reply as text.
     * @since 2.3.0
     */
    override fun toString(): String = "InputRequired($requests)"
}
