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

package com.davils.kapi.mcp.server

import com.davils.kapi.mcp.server.internal.StateSeal
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.positive
import com.davils.kore.core.validation.violation.ViolationCode
import com.davils.krypt.primitive.key.SecretKey
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * How a server asks the person at a client, when a call answers with
 * [com.davils.kapi.mcp.core.reply.InputRequired].
 *
 * A client of the version 2026-07-28 gets the questions as the answer to its call and calls again with what the person
 * said. What the call needs back meanwhile travels through the client, encrypted and bound to the caller, to the call
 * and to a time, so that nobody reads, changes or uses it for something else. A client of an older version is asked
 * over the open connection. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class QuestionSettings internal constructor(builder: QuestionSettingsBuilder) : Validatable {
    /**
     * The keys that protect what travels through the client, of 256 bits each. The first one encrypts and every one
     * decrypts, so that a key can be replaced. Empty for a random key per server, which only that server knows.
     *
     * @since 2.3.0
     */
    public val keys: List<SecretKey> = builder.keys.immutableList()

    /**
     * How long a person has to answer.
     *
     * @since 2.3.0
     */
    public val timeout: Duration = builder.timeout

    /**
     * How often one call may ask; zero for a server that never asks.
     *
     * @since 2.3.0
     */
    public val maxRounds: Int = builder.maxRounds

    /**
     * Tells when an answer comes too late.
     *
     * @since 2.3.0
     */
    public val clock: Clock = builder.clock

    override fun ValidationScope.validate() {
        inRange(::maxRounds, maxRounds, 0..MAX_ROUNDS)
        positive(::timeout, timeout)
        atMost(property = ::timeout, value = timeout, maximum = MAX_TIMEOUT)
        val areStrong = keys.all { key -> key.bits == StateSeal.KEY_BITS }
        if (!areStrong) fail(::keys, "must have ${StateSeal.KEY_BITS} bits", ViolationCode.INVALID)
    }

    /**
     * Shows the settings, never a key.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String = "QuestionSettings(keys=${keys.size}, timeout=$timeout, maxRounds=$maxRounds)"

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
