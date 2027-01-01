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

import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

private const val DEFAULT_ENTRIES: Int = 1_000

/**
 * Declares [LoggingSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class LoggingSettingsBuilder internal constructor() : ValidatingBuilder<LoggingSettings>() {
    override val subject: String get() = "logging settings"

    /**
     * See [LoggingSettings.isEnabled]; `true` within [ServerProfileBuilder.logging]. A profile that does not declare it
     * tells nothing, because the version 2026-07-28 advises against it.
     *
     * @since 2.3.0
     */
    public var isEnabled: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoggingSettings.level]; `null` by default.
     *
     * @since 2.3.0
     */
    public var level: LogLevel? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoggingSettings.maxEntries]; 1,000 by default.
     *
     * @since 2.3.0
     */
    public var maxEntries: Int = DEFAULT_ENTRIES
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): LoggingSettings = LoggingSettings(this)
}
