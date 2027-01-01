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
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange

/**
 * How a client hears what a call says about itself through [com.davils.kapi.mcp.core.call.CallContext.log].
 *
 * A client says which level it wants, with every request of the version 2026-07-28 and once per session of an older
 * one. The version 2026-07-28 advises against new use of it: a server that is watched writes its own logs and
 * telemetry, which no client can turn off. Immutable.
 *
 * @since 2.3.0
 */
public class LoggingSettings internal constructor(builder: LoggingSettingsBuilder) : Validatable {
    /**
     * Whether clients can hear anything at all.
     *
     * @since 2.3.0
     */
    public val isEnabled: Boolean = builder.isEnabled

    /**
     * The lowest level a session of an older version hears until its client says what it wants, or `null` for nothing.
     *
     * @since 2.3.0
     */
    public val level: LogLevel? = builder.level

    /**
     * The most entries one request tells. What comes after them is left out.
     *
     * @since 2.3.0
     */
    public val maxEntries: Int = builder.maxEntries

    override fun ValidationScope.validate() {
        inRange(::maxEntries, maxEntries, 1..MAX_ENTRIES)
    }

    /**
     * Shows the settings.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String =
        "LoggingSettings(isEnabled=$isEnabled, level=${level ?: "none"}, maxEntries=$maxEntries)"

    /**
     * Holds the limit of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The most entries [maxEntries] allows.
         *
         * @since 2.3.0
         */
        public const val MAX_ENTRIES: Int = 100_000
    }
}
