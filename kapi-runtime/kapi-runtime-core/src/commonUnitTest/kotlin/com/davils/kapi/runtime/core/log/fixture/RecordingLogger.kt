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

package com.davils.kapi.runtime.core.log.fixture

import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.LoggerName
import com.davils.kore.kheck.record.LogEvent

internal class RecordingLogger(
    override val name: LoggerName = LoggerName.ROOT,
    private val threshold: LogLevel = LogLevel.Trace,
    private val written: MutableList<Written> = mutableListOf(),
) : Logger {
    val records: List<Written> get() = written.toList()

    override fun isEnabled(level: LogLevel): Boolean = level != LogLevel.Off && level.isAtLeast(threshold)

    override fun emit(level: LogLevel, event: LogEvent) {
        if (isEnabled(level)) written += Written(name.value, level, event)
    }

    override fun child(name: String): Logger = RecordingLogger(this.name.child(name), threshold, written)

    class Written(val logger: String, val level: LogLevel, val event: LogEvent) {
        val fields: Map<String, String> get() = event.fields.mapValues { [_, value] -> value.toString() }

        override fun toString(): String = "$level $logger ${event.message} $fields"
    }
}
