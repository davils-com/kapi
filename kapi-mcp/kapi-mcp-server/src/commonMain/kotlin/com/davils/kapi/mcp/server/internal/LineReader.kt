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

package com.davils.kapi.mcp.server.internal

import kotlinx.io.Source
import kotlinx.io.bytestring.ByteString
import kotlinx.io.indexOf
import kotlinx.io.readByteArray
import kotlinx.io.readByteString

private const val LINE_FEED: Byte = 0x0A

internal class LineReader(private val source: Source, private val maxBytes: Long) {
    fun next(): Line? {
        if (source.exhausted()) return null
        val end = source.indexOf(LINE_FEED, endIndex = maxBytes + 1)
        val isTooLong = end < 0 && source.request(maxBytes + 1)
        if (isTooLong) skip()
        return Line(content = null).takeIf { isTooLong } ?: Line(contentOf(end))
    }

    private fun contentOf(end: Long): ByteString {
        if (end < 0) return ByteString(source.readByteArray())
        val content = source.readByteString(end.toInt())
        source.skip(1)
        return content
    }

    private fun skip() {
        do {
            val isOver = source.exhausted() || source.readByte() == LINE_FEED
        } while (!isOver)
    }

    data class Line(val content: ByteString?)
}
