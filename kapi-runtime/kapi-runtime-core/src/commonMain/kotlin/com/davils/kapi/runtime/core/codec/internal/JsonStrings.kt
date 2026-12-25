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

import com.davils.kapi.runtime.core.internal.PercentCoding

private const val QUOTE: Char = '"'

private const val BACKSLASH: Char = '\\'

private const val UNICODE: Char = 'u'

private const val HEX_DIGITS: Int = 4

private const val RADIX: Int = 16

private const val BACKSPACE: Char = '\b'

private const val FORM_FEED: Char = '\u000C'

private val escapes: Map<Char, Char> = mapOf(
    QUOTE to QUOTE,
    BACKSLASH to BACKSLASH,
    '/' to '/',
    'b' to BACKSPACE,
    'f' to FORM_FEED,
    'n' to '\n',
    'r' to '\r',
    't' to '\t',
)

internal class JsonStrings(private val text: String, private val budget: TreeBudget) {
    fun read(start: Int): Pair<String, Int> {
        val end = plainEnd(start)
        if (text.getOrNull(end) == QUOTE) return text.substring(startIndex = start, endIndex = end) to end + 1
        return escaped(start, end)
    }

    private fun escaped(start: Int, firstEscape: Int): Pair<String, Int> {
        val out = StringBuilder()
        out.append(text, start, firstEscape)
        var index = firstEscape
        while (text.getOrNull(index) == BACKSLASH && !budget.isBroken) {
            val next = escape(out, index + 1)
            index = plainEnd(next)
            out.append(text, next, index)
        }
        if (text.getOrNull(index) != QUOTE) budget.fail(JsonReader.ENDS_EARLY)
        return out.toString() to index + 1
    }

    private fun escape(out: StringBuilder, index: Int): Int {
        val char = text.getOrNull(index)
        val code = char?.takeIf { found -> found == UNICODE }?.let { _ -> codeAt(index + 1) }
        val plain = escapes[char]
        val found = plain ?: code
        if (found == null) budget.fail("A JSON string holds a malformed escape")
        found?.let(out::append)
        val length = 1 + (HEX_DIGITS.takeIf { code != null } ?: 0)
        return minOf(a = index + length, b = text.length)
    }

    private fun codeAt(start: Int): Char? {
        val end = minOf(a = start + HEX_DIGITS, b = text.length)
        val digits = text.substring(startIndex = minOf(a = start, b = end), endIndex = end)
        val isCode = digits.length == HEX_DIGITS && digits.all(PercentCoding::isHex)
        val code = digits.takeIf { isCode } ?: return null
        return code.toInt(RADIX).toChar()
    }

    private fun plainEnd(start: Int): Int {
        var index = start
        while (index < text.length && text[index] != QUOTE && text[index] != BACKSLASH) index += 1
        return index
    }
}
