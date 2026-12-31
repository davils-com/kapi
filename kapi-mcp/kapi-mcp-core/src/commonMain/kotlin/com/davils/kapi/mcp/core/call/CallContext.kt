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

package com.davils.kapi.mcp.core.call

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasSize
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.orderedCopy
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.violation.ViolationCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val ANSWERS_MESSAGE: String = "must hold at most ${ContributionLimits.MAX_QUESTIONS} answers"

/**
 * What comes with a call besides its arguments: who calls, the answers to earlier questions and where progress goes.
 * Made with [callContext]. Immutable and thread-safe.
 *
 * @since 2.3.0
 */
public class CallContext internal constructor(builder: CallContextBuilder) : Validatable {
    /**
     * Who calls.
     *
     * @since 2.3.0
     */
    public val caller: Caller = builder.caller

    /**
     * What the protocol calls `_meta`: data beside the arguments, which comes from the caller.
     *
     * @since 2.3.0
     */
    public val metadata: JsonObject = builder.metadata

    /**
     * The answers to the questions of the last [com.davils.kapi.mcp.core.reply.InputRequired], by their keys; empty for
     * a first call. They come from the caller.
     *
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    public val answers: Map<String, InputAnswer> = builder.answers.orderedCopy()

    /**
     * The state of the last [com.davils.kapi.mcp.core.reply.InputRequired], or `null` for a first call. Whoever hands
     * it to a catalog must have made sure that the caller did not change it.
     *
     * @since 2.3.0
     */
    public val state: JsonElement? = builder.state

    /**
     * Through how many other calls this one came about; `0` for a call of a client.
     *
     * @since 2.3.0
     */
    public val depth: Int = builder.depth

    private val sink: ProgressSink? = builder.sink

    /**
     * Whether somebody takes the progress of the call. Without one, [progress] does nothing.
     *
     * @since 2.3.0
     */
    public val isProgressWanted: Boolean get() = sink != null

    override fun ValidationScope.validate() {
        hasSize(::metadata, metadata)
        state?.let { value -> hasSize(::state, value) }
        if (answers.size > ContributionLimits.MAX_QUESTIONS) fail(::answers, ANSWERS_MESSAGE, ViolationCode.TOO_MANY)
        if (depth < 0) fail(::depth, "must not be negative", ViolationCode.OUT_OF_RANGE)
    }

    /**
     * Tells the client how far the call is. It does nothing for a client that did not ask for it, and a client that is
     * gone does not fail the call.
     *
     * @param done how much is done, more with every report.
     * @param total how much there is to do, or `null` if unknown.
     * @param message what happens at the moment, or `null`.
     * @since 2.3.0
     */
    public suspend fun progress(done: Double, total: Double? = null, message: String? = null) {
        val target = sink ?: return
        val _ = attempted { target.report(done = done, total = total, message = message) }
    }

    /**
     * Returns the context for a call this call makes, such as one of another tool. It keeps the caller, counts one
     * level more and carries neither the answers nor the state, which belong to this call.
     *
     * @return the context.
     * @since 2.3.0
     */
    public fun nested(): CallContext {
        val outer = this
        return callContext {
            caller = outer.caller
            depth = outer.depth + 1
            sink = outer.sink
        }
    }

    internal fun resumed(answers: Map<String, InputAnswer>, state: JsonElement?): CallContext {
        val outer = this
        return callContext {
            caller = outer.caller
            metadata = outer.metadata
            depth = outer.depth
            sink = outer.sink
            this.answers = answers
            this.state = state
        }
    }

    /**
     * Shows the caller and the depth, never what came with the call.
     *
     * @return the context as text.
     * @since 2.3.0
     */
    override fun toString(): String = "CallContext($caller, depth=$depth)"

    /**
     * Holds the empty context.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The context of a first call of an anonymous caller.
         *
         * @since 2.3.0
         */
        public val EMPTY: CallContext = callContext { }
    }
}
