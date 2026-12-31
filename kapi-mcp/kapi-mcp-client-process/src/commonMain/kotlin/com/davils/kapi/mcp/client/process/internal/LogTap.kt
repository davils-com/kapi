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

package com.davils.kapi.mcp.client.process.internal

import com.davils.kapi.mcp.client.process.ProcessLineSettings
import com.davils.kapi.mcp.client.process.ProgramLog
import com.davils.kapi.mcp.client.process.ProgramLogEntry
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.text.SafeText
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration.Companion.seconds

private const val BYTES_PER_CHARACTER: Int = 4

@OptIn(DavilsInternal::class)
internal class LogTap(private val settings: ProcessLineSettings) {
    private val lines: LineSplitter = LineSplitter(settings.maxLogLength * BYTES_PER_CHARACTER)

    private val quota: Quota = Quota(most = settings.maxLogLines, period = 1.seconds, timeSource = settings.timeSource)

    private var skipped: Long = 0

    fun take(bytes: ByteString) {
        settings.log?.let { log -> lines.split(bytes).forEach { line -> pass(line, log) } }
    }

    fun end() {
        settings.log?.let { log -> lines.rest().forEach { line -> pass(line, log) } }
    }

    private fun pass(line: Line, log: ProgramLog) {
        if (!quota.take()) {
            skipped += 1
            return
        }
        val text = SafeText.text(line.text(), settings.maxLogLength)
        val entry = ProgramLogEntry(text = text, skipped = skipped)
        skipped = 0
        val _ = isolated { log.log(entry) }
    }
}
