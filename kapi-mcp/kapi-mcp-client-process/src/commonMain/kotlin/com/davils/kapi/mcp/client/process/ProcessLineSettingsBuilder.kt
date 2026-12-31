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
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.knot.environment.Environment
import com.davils.kore.core.Limits
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val DEFAULT_MESSAGE_BYTES: Int = 8 * 1_024 * 1_024

private const val DEFAULT_STARTS: Int = 5

private const val DEFAULT_LOG_LINES: Int = 100

/**
 * Declares [ProcessLineSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class ProcessLineSettingsBuilder internal constructor(
    internal val endpoint: RemoteEndpoint,
) : ValidatingBuilder<ProcessLineSettings>() {
    override val subject: String get() = "process line settings"

    /**
     * See [ProcessLineSettings.environment]; [Environment.EMPTY] by default. Many programs need a few variables of the
     * machine, such as `PATH`, `HOME` or, on Windows, `SystemRoot`:
     * ```
     * environment = environment(Environment.SYSTEM) { filter { include("PATH", "HOME") } }
     * ```
     *
     * @since 2.3.0
     */
    public var environment: Environment = Environment.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.isSearched]; `false` by default.
     *
     * @since 2.3.0
     */
    public var isSearched: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.secrets]; `null` by default.
     *
     * @since 2.3.0
     */
    public var secrets: SecretSource? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.lifetime]; without a bound by default.
     *
     * @since 2.3.0
     */
    public var lifetime: Duration = Duration.INFINITE
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.exitGrace]; two seconds by default.
     *
     * @since 2.3.0
     */
    public var exitGrace: Duration = 2.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.maxMessageBytes]; 8 MiB by default, as much as a connection takes by default.
     *
     * @since 2.3.0
     */
    public var maxMessageBytes: Int = DEFAULT_MESSAGE_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.maxStarts]; five by default.
     *
     * @since 2.3.0
     */
    public var maxStarts: Int = DEFAULT_STARTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.startPeriod]; one minute by default.
     *
     * @since 2.3.0
     */
    public var startPeriod: Duration = 1.minutes
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.log]; `null` by default.
     *
     * @since 2.3.0
     */
    public var log: ProgramLog? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.maxLogLines]; 100 by default.
     *
     * @since 2.3.0
     */
    public var maxLogLines: Int = DEFAULT_LOG_LINES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.maxLogLength]; [Limits.MAX_MESSAGE_LENGTH] by default, which is also the most.
     *
     * @since 2.3.0
     */
    public var maxLogLength: Int = Limits.MAX_MESSAGE_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProcessLineSettings.timeSource]; [TimeSource.Monotonic] by default.
     *
     * @since 2.3.0
     */
    public var timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): ProcessLineSettings = ProcessLineSettings(this)
}
