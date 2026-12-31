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

package com.davils.kapi.mcp.server.line

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.principal.Principal
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.nonNegative
import com.davils.kore.core.validation.violation.ViolationCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration

/**
 * For whom a [LineServer] acts and how much it takes. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class LineServerSettings internal constructor(builder: LineServerSettingsBuilder) : Validatable {
    /**
     * Who the application says is at the other end, such as the user who started the program, or `null`.
     *
     * @since 2.3.0
     */
    public val principal: Principal? = builder.principal

    /**
     * What [principal] may do in the operations of the own API.
     *
     * @since 2.3.0
     */
    public val scopes: Set<String> = builder.scopes.immutableSet()

    /**
     * Reads the messages, with its limits of depth and size.
     *
     * @since 2.3.0
     */
    public val codecs: Codecs = builder.codecs

    /**
     * The longest message in bytes. A longer one is refused and skipped.
     *
     * @since 2.3.0
     */
    public val maxLineBytes: Long = builder.maxLineBytes

    /**
     * How long calls may go on after the client closed its side, before they are cancelled.
     *
     * @since 2.3.0
     */
    public val drainTimeout: Duration = builder.drainTimeout

    /**
     * Where the reading and writing blocks.
     *
     * @since 2.3.0
     */
    public val blocking: CoroutineDispatcher = builder.blocking

    /**
     * What the calls run in, such as a dispatcher.
     *
     * @since 2.3.0
     */
    public val context: CoroutineContext = builder.context

    override fun ValidationScope.validate() {
        inRange(::maxLineBytes, maxLineBytes, 1L..Codecs.HARD_CONTENT_BYTES.toLong())
        nonNegative(::drainTimeout, drainTimeout)
        val isHeld = scopes.isEmpty() || principal != null
        if (!isHeld) fail(::scopes, "need a principal who holds them", ViolationCode.INVALID)
    }

    /**
     * Shows the settings.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String = "LineServerSettings(principal=${principal ?: "none"}, " +
        "maxLineBytes=$maxLineBytes, drainTimeout=$drainTimeout)"
}
