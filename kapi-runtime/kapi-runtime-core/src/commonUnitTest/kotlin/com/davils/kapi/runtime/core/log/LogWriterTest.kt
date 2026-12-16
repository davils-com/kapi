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

package com.davils.kapi.runtime.core.log

import com.davils.kapi.runtime.core.log.fixture.RecordingLogger
import com.davils.kapi.runtime.core.log.fixture.ThrowingLogger
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val MESSAGE: String = "Something happened."

private const val FLOOD: Int = 9

private const val CLIENT: String = "client"

private val powers: List<String> = listOf("1", "2", "4", "8")

@OptIn(DavilsInternal::class)
private fun builtRecords(writer: LogWriter): Int {
    var built = 0
    writer.write(LogLevel.Warn) {
        built += 1
        MESSAGE
    }
    return built
}

@OptIn(DavilsInternal::class)
class LogWriterTest : FunSpec({
    test("counts occurrences and reports the first, the second and every further power of two") {
        val occurrences = Occurrences()

        val reported = List(FLOOD) { occurrences.next() }

        reported.filter { count -> count > 0L }.map(Long::toString) shouldContainExactly powers
        reported.count { count -> count == 0L } shouldBe FLOOD - powers.size
    }

    test("writes a record to the child of its logger with the fields the event adds") {
        val logger = RecordingLogger()
        val writer = LogWriter(logger, CLIENT)

        writer.write(LogLevel.Warn) {
            field(name = "kapi.operation", value = "listPets")
            MESSAGE
        }

        val record = logger.records.single()
        record.logger shouldBe CLIENT
        record.level shouldBe LogLevel.Warn
        record.event.message shouldBe MESSAGE
        record.fields shouldContainExactly mapOf("kapi.operation" to "\"listPets\"")
        writer.isActive shouldBe true
    }

    test("writes a repeated record at its powers of two with the count so far") {
        val logger = RecordingLogger()
        val writer = LogWriter(logger, "server")
        val occurrences = Occurrences()

        repeat(FLOOD) { writer.repeated(occurrences, LogLevel.Info) { MESSAGE } }

        logger.records.map { record -> record.fields[LogWriter.OCCURRENCES] } shouldContainExactly powers
    }

    test("builds no record for a level the logger does not write") {
        val logger = RecordingLogger(threshold = LogLevel.Error)

        builtRecords(LogWriter(logger, CLIENT)) shouldBe 0
        logger.records.shouldBeEmpty()
    }

    test("writes nothing and builds nothing without a logger") {
        val writer = LogWriter(Logger.None, CLIENT)
        val occurrences = Occurrences()

        writer.repeated(occurrences, LogLevel.Error) { MESSAGE }

        writer.isActive shouldBe false
        occurrences.next() shouldBe 1L
    }

    test("contains a logger that throws or cannot make its child") {
        val broken = LogWriter(ThrowingLogger(isChildFailing = false), CLIENT)
        val childless = LogWriter(ThrowingLogger(isChildFailing = true), CLIENT)

        broken.write(LogLevel.Error) { MESSAGE }
        childless.write(LogLevel.Error) { MESSAGE }

        broken.isActive shouldBe true
        childless.isActive shouldBe true
    }
})
