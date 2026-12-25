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

package com.davils.kapi.runtime.core.codec.internal

import kotlinx.io.bytestring.ByteString

internal class ByteWindow {
    private var bytes: ByteArray = ByteArray(0)

    private var start: Int = 0

    private var end: Int = 0

    val size: Int get() = end - start

    operator fun get(index: Int): Byte = bytes[start + index]

    fun append(chunk: ByteString) {
        reserve(chunk.size)
        chunk.copyInto(destination = bytes, destinationOffset = end)
        end += chunk.size
    }

    fun indexOf(pattern: ByteArray): Int {
        val last = size - pattern.size
        var at = 0
        while (at <= last && !startsWith(pattern, at)) at += 1
        return at.takeIf { found -> found <= last } ?: -1
    }

    fun startsWith(pattern: ByteArray, at: Int = 0): Boolean {
        val isInside = at >= 0 && at + pattern.size <= size
        var matched = 0
        while (isInside && matched < pattern.size && this[at + matched] == pattern[matched]) matched += 1
        return isInside && matched == pattern.size
    }

    fun take(count: Int): ByteArray {
        val taken = bytes.copyOfRange(fromIndex = start, toIndex = start + count)
        drop(count)
        return taken
    }

    fun drop(count: Int) {
        start = minOf(a = start + count, b = end)
    }

    private fun reserve(count: Int) {
        if (end + count <= bytes.size) return
        val needed = size + count
        val isRoomy = needed <= bytes.size && start >= size
        val target = bytes.takeIf { isRoomy } ?: ByteArray(maxOf(a = needed, b = size * 2))
        bytes.copyInto(destination = target, destinationOffset = 0, startIndex = start, endIndex = end)
        bytes = target
        end = size
        start = 0
    }
}
