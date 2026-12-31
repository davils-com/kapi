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

import com.davils.kapi.mcp.server.internal.blockingDispatcher
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.core.principal.Principal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val DEFAULT_LINE_BYTES: Long = 4L * 1_024 * 1_024

/**
 * Declares [LineServerSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class LineServerSettingsBuilder internal constructor(
    waiting: CoroutineDispatcher = blockingDispatcher(),
    working: CoroutineContext = Dispatchers.Default,
) : ValidatingBuilder<LineServerSettings>() {
    override val subject: String get() = "line server settings"

    /**
     * See [LineServerSettings.principal]; `null` by default.
     *
     * @since 2.3.0
     */
    public var principal: Principal? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LineServerSettings.scopes]; empty by default.
     *
     * @since 2.3.0
     */
    public var scopes: Set<String> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LineServerSettings.codecs]; [Codecs.Default] by default.
     *
     * @since 2.3.0
     */
    public var codecs: Codecs = Codecs.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LineServerSettings.maxLineBytes]; 4 MiB by default.
     *
     * @since 2.3.0
     */
    public var maxLineBytes: Long = DEFAULT_LINE_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LineServerSettings.drainTimeout]; five seconds by default.
     *
     * @since 2.3.0
     */
    public var drainTimeout: Duration = 5.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LineServerSettings.blocking]; the dispatcher for blocking work by default.
     *
     * @since 2.3.0
     */
    public var blocking: CoroutineDispatcher = waiting
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LineServerSettings.context]; [Dispatchers.Default] by default.
     *
     * @since 2.3.0
     */
    public var context: CoroutineContext = working
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): LineServerSettings = LineServerSettings(this)
}
