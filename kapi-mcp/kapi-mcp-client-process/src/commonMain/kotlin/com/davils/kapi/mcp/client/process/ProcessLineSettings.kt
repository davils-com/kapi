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

package com.davils.kapi.mcp.client.process

import com.davils.kapi.mcp.client.SecretSource
import com.davils.kapi.mcp.client.process.internal.Programs
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.knot.environment.Environment
import com.davils.kore.core.Limits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.nonNegative
import com.davils.kore.core.validation.positive
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.reflect.KProperty
import kotlin.time.Duration
import kotlin.time.TimeSource

private const val NO_PROGRAM: String = "belongs to a server that is no program on this machine"

private const val NOT_ABSOLUTE: String = "must be true for a program without an absolute path"

private const val NO_SECRETS: String = "has to be set, because a variable of the program is a secret"

private val separators: Set<Char> = setOf('/', '\\')

/**
 * How a program on this machine is started, watched and ended. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ProcessLineSettings internal constructor(builder: ProcessLineSettingsBuilder) : Validatable {
    internal val endpoint: RemoteEndpoint = builder.endpoint

    /**
     * The variables the program starts with, below the ones its description names. The program sees nothing else of the
     * environment of the application.
     *
     * @since 2.3.0
     */
    public val environment: Environment = builder.environment

    /**
     * Whether a program without an absolute path is looked up on the `PATH` of its own [environment]. A search finds
     * whatever stands first there, so without it only an absolute path is accepted.
     *
     * @since 2.3.0
     */
    public val isSearched: Boolean = builder.isSearched

    /**
     * Where the values of the secret variables come from, or `null` for a program without one. It is asked at every
     * start.
     *
     * @since 2.3.0
     */
    public val secrets: SecretSource? = builder.secrets

    /**
     * How long one start of the program may run. A connection starts it again when it needs it.
     *
     * @since 2.3.0
     */
    public val lifetime: Duration = builder.lifetime

    /**
     * How long the program may take to exit by itself once its standard input is closed.
     *
     * @since 2.3.0
     */
    public val exitGrace: Duration = builder.exitGrace

    /**
     * The largest message of the program, in bytes. A program that sends a larger one is ended.
     *
     * @since 2.3.0
     */
    public val maxMessageBytes: Int = builder.maxMessageBytes

    /**
     * How often the program may be started within [startPeriod]. Above that, a question fails without a start, so a
     * program that ends at once is not started again and again.
     *
     * @since 2.3.0
     */
    public val maxStarts: Int = builder.maxStarts

    /**
     * The time [maxStarts] counts in.
     *
     * @since 2.3.0
     */
    public val startPeriod: Duration = builder.startPeriod

    /**
     * Takes what the program writes to its standard error, or `null` to drop it.
     *
     * @since 2.3.0
     */
    public val log: ProgramLog? = builder.log

    /**
     * How many lines per second reach [log]. The others are counted in [ProgramLogEntry.skipped].
     *
     * @since 2.3.0
     */
    public val maxLogLines: Int = builder.maxLogLines

    /**
     * The longest text of an entry for [log], in characters.
     *
     * @since 2.3.0
     */
    public val maxLogLength: Int = builder.maxLogLength

    /**
     * What tells the line how much time passed.
     *
     * @since 2.3.0
     */
    public val timeSource: TimeSource.WithComparableMarks = builder.timeSource

    override fun ValidationScope.validate() {
        program()
        positive(::maxMessageBytes, maxMessageBytes)
        positive(::maxStarts, maxStarts)
        nonNegative(::maxLogLines, maxLogLines)
        positive(::maxLogLength, maxLogLength)
        atMost(::maxLogLength, value = maxLogLength, maximum = Limits.MAX_MESSAGE_LENGTH)
        aboveZero(::lifetime, lifetime)
        aboveZero(::exitGrace, exitGrace)
        aboveZero(::startPeriod, startPeriod)
    }

    override fun toString(): String =
        "ProcessLineSettings(${SafeText.text(endpoint.toString())}, isSearched=$isSearched)"

    private fun ValidationScope.program() {
        val program = endpoint as? RemoteEndpoint.Process
        if (program == null) {
            fail(::endpoint, NO_PROGRAM, ProcessLineViolationCodes.NO_PROGRAM)
            return
        }
        if (!isSearched && program.executable.none(separators::contains)) {
            fail(::isSearched, NOT_ABSOLUTE, ProcessLineViolationCodes.PATH_NOT_ABSOLUTE)
        }
        if (secrets == null && program.secretVariables.isNotEmpty()) {
            fail(::secrets, NO_SECRETS, ProcessLineViolationCodes.SECRETS_MISSING)
        }
        val _ = Programs.command(program = program, base = environment, secrets = emptyMap())
    }

    private fun ValidationScope.aboveZero(property: KProperty<*>, time: Duration) {
        if (!time.isPositive()) fail(property, "must be above zero", ViolationCode.OUT_OF_RANGE)
    }
}
