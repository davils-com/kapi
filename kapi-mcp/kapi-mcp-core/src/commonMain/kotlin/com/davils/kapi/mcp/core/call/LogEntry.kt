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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a server tells its client about a call while it runs. Immutable.
 *
 * It leaves the server: it holds no password, no key, no data of other people and nothing about the inside of the
 * server that helps an attacker.
 *
 * @property level how grave it is.
 * @property data what happened, a text or any other JSON.
 * @property logger which part of the server says it, or `null`.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class LogEntry(public val level: LogLevel, public val data: JsonElement, public val logger: String? = null) {
    private val fields: List<Any?> get() = listOf(level, data, logger)

    /**
     * Makes an entry of a text.
     *
     * @param level how grave it is.
     * @param text what happened.
     * @param logger which part of the server says it, or `null`.
     * @since 2.3.0
     */
    public constructor(level: LogLevel, text: String, logger: String? = null) :
        this(level = level, data = JsonPrimitive(text), logger = logger)

    /**
     * Compares the level, the data and the logger.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same entry.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is LogEntry && fields == other.fields

    /**
     * Returns the hash code of the entry.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the level and the logger, never the data.
     *
     * @return the entry as text.
     * @since 2.3.0
     */
    override fun toString(): String = "LogEntry($level, logger=${logger?.let(SafeText::quoted) ?: "none"})"
}
