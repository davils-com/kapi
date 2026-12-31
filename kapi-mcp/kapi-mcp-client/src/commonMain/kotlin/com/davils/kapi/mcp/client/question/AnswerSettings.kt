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

package com.davils.kapi.mcp.client.question

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.positive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * Who answers when a server needs something before it finishes a call. A server learns that it may ask only for what
 * somebody answers, so that by default it asks nothing. Immutable.
 *
 * @since 2.3.0
 */
public class AnswerSettings internal constructor(builder: AnswerSettingsBuilder) : Validatable {
    /**
     * Who asks a person for input, or `null`.
     *
     * @since 2.3.0
     */
    public val forms: QuestionHandler? = builder.forms

    /**
     * Who asks a person to visit an address, or `null`.
     *
     * @since 2.3.0
     */
    public val links: QuestionHandler? = builder.links

    /**
     * Who asks the model of the application, or `null`.
     *
     * @since 2.3.0
     */
    public val sampling: SamplingHandler? = builder.sampling

    /**
     * Who knows the folders the application works in, or `null`.
     *
     * @since 2.3.0
     */
    public val roots: RootSource? = builder.roots

    /**
     * Whether what a server wants to know from a person goes on to whoever made the call, as
     * [com.davils.kapi.mcp.core.reply.InputRequired] with the name of the server in it, instead of to [forms] and
     * [links]. Only a server of the version 2026-07-28 can wait that long; an older one asks [forms] and [links].
     *
     * @since 2.3.0
     */
    public val isPassingOn: Boolean = builder.isPassingOn

    /**
     * How often one call may ask.
     *
     * @since 2.3.0
     */
    public val maxRounds: Int = builder.maxRounds

    /**
     * How many questions of the server may be open at once; it gets no answer to the ones above.
     *
     * @since 2.3.0
     */
    public val maxOpen: Int = builder.maxOpen

    /**
     * How long an answer may take.
     *
     * @since 2.3.0
     */
    public val timeout: Duration = builder.timeout

    override fun ValidationScope.validate() {
        inRange(::maxRounds, maxRounds, 0..MAX_ROUNDS)
        positive(::maxOpen, maxOpen)
        positive(::timeout, timeout)
        atMost(property = ::timeout, value = timeout, maximum = MAX_TIMEOUT)
    }

    override fun toString(): String =
        "AnswerSettings(isPassingOn=$isPassingOn, maxRounds=$maxRounds, maxOpen=$maxOpen, timeout=$timeout)"

    /**
     * Holds the ceilings of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The most rounds, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_ROUNDS: Int = 64

        /**
         * The longest [timeout].
         *
         * @since 2.3.0
         */
        public val MAX_TIMEOUT: Duration = 1.days
    }
}
