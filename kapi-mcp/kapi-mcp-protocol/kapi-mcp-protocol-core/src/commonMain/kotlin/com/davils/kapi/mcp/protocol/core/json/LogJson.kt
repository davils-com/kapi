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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private const val LEVEL: String = "level"

private const val LOGGER: String = "logger"

private const val DATA: String = "data"

/**
 * Writes and reads what a server says about a call, and how much of it a client wants.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object LogJson {
    private val levels: Map<String, LogLevel> = LogLevel.entries.associateBy(::nameOf)

    /**
     * Returns the name of a level in the protocol.
     *
     * @param level the level.
     * @return the name.
     * @since 2.3.0
     */
    public fun nameOf(level: LogLevel): String = level.name.lowercase()

    /**
     * Returns the level of a name.
     *
     * @param name the name, or `null`.
     * @return the level, or `null` if the protocol has none of that name.
     * @since 2.3.0
     */
    public fun levelOrNull(name: String?): LogLevel? = levels[name]

    /**
     * Writes the parameters of `logging/setLevel`.
     *
     * @param level the lowest level that is wanted.
     * @return the parameters.
     * @since 2.3.0
     */
    public fun asking(level: LogLevel): JsonObject = JsonObject(mapOf(LEVEL to JsonPrimitive(nameOf(level))))

    /**
     * Reads the parameters of `logging/setLevel`.
     *
     * @param params the parameters, which may come from an attacker.
     * @return the lowest level that is wanted, or what is wrong.
     * @since 2.3.0
     */
    public fun levelIn(params: JsonObject): Outcome<LogLevel, ProtocolFailure> {
        val level = levelOrNull(Reading.textOrNull(params, LEVEL))
        return level?.let { found -> Outcome.Success(found) }
            ?: Outcome.Failure(ProtocolFailure.invalidParams("$LEVEL must be one the protocol has"))
    }

    /**
     * Writes an entry.
     *
     * @param entry the entry.
     * @return the parameters of `notifications/message`.
     * @since 2.3.0
     */
    public fun write(entry: LogEntry): JsonObject = buildJsonObject {
        text(name = LEVEL, value = nameOf(entry.level))
        text(name = LOGGER, value = entry.logger)
        put(DATA, entry.data)
    }

    /**
     * Reads an entry.
     *
     * @param params the parameters of `notifications/message`, which may come from an attacker.
     * @return the entry, or `null` if [params] hold none.
     * @since 2.3.0
     */
    public fun entryOrNull(params: JsonObject): LogEntry? {
        val level = levelOrNull(Reading.textOrNull(params, LEVEL)) ?: return null
        return params[DATA]?.let { data ->
            LogEntry(level = level, data = data, logger = Reading.textOrNull(params, LOGGER))
        }
    }
}
