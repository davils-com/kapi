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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.fixture.RecordingLogger
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val NAME: String = "list"

private const val SECRET: String = "secret"

private fun written(write: ServerLog.() -> Unit): RecordingLogger.Written {
    val logger = RecordingLogger()
    ServerLog(logger).write()
    return logger.records.single()
}

class ServerLogTest : FunSpec({
    listOf(
        Triple<String, LogLevel, ServerLog.() -> Unit>(
            "The server refused a request because too many credentials of its address failed.",
            LogLevel.Warn,
        ) { locked(NAME) },
        Triple<String, LogLevel, ServerLog.() -> Unit>(
            "A client left before the server had written the whole reply.",
            LogLevel.Info,
        ) { left(NAME) },
        Triple<String, LogLevel, ServerLog.() -> Unit>(
            "The server ended a stream that wrote nothing for too long.",
            LogLevel.Warn,
        ) { idled(NAME) },
    ).forEach { [message, level, write] ->
        test("a record names the operation, and nothing else: $message") {
            val record = written(write)

            record.event.message shouldBe message
            record.logger shouldBe "server"
            record.level shouldBe level
            record.fields shouldBe mapOf("kapi.operation" to "\"$NAME\"", "kapi.occurrences" to "1")
        }
    }

    test("an outage is an error with the type of its failure, or unknown when the type has no name") {
        val named = written { uncheckable(NAME, IllegalStateException(SECRET)) }
        val nameless = written { uncheckable(NAME, object : IllegalStateException(SECRET) {}) }

        named.level shouldBe LogLevel.Error
        named.fields["error.type"] shouldBe "\"IllegalStateException\""
        nameless.fields["error.type"] shouldBe "\"unknown\""
        (SECRET in named.toString()) shouldBe false
    }
})
