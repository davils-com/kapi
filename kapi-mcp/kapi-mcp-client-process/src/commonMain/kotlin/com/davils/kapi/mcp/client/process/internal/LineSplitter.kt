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

import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.indexOf
import kotlinx.io.readByteArray

private const val BREAK: Byte = '\n'.code.toByte()

internal class LineSplitter(private val limit: Int) {
    private val held: Buffer = Buffer()

    private var isSkipping: Boolean = false

    fun split(bytes: ByteString): List<Line> {
        val lines = mutableListOf<Line>()
        var start = 0
        var end = bytes.indexOf(BREAK)
        while (end >= 0) {
            hold(bytes, start, end)?.let(lines::add)
            complete()?.let(lines::add)
            start = end + 1
            end = bytes.indexOf(BREAK, start)
        }
        hold(bytes, start, bytes.size)?.let(lines::add)
        return lines
    }

    fun rest(): List<Line> = listOfNotNull(complete()?.takeIf { line -> !line.isEmpty })

    private fun hold(bytes: ByteString, start: Int, end: Int): Line? {
        if (isSkipping) return null
        val free = limit - held.size.toInt()
        val length = end - start
        val part = bytes.toByteArray(startIndex = start, endIndex = start + length.coerceAtMost(free))
        held.write(part)
        isSkipping = length > free
        return held.takeIf { isSkipping }?.let { cut -> Line(bytes = cut.readByteArray(), isCut = true) }
    }

    private fun complete(): Line? {
        val line = Line(bytes = held.readByteArray(), isCut = false).takeUnless { isSkipping }
        isSkipping = false
        return line
    }
}
