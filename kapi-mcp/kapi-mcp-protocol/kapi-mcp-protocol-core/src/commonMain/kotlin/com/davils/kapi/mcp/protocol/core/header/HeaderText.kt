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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.core.header

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import kotlin.io.encoding.Base64

private const val PREFIX: String = "=?base64?"

private const val SUFFIX: String = "?="

/**
 * Writes any text into a header field and reads it again.
 *
 * What a field cannot hold as it is, such as a line break or a letter beyond ASCII, travels as
 * `=?base64?…?=`.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object HeaderText {
    /**
     * Writes a text as the value of a field.
     *
     * @param text the text.
     * @return the value.
     * @since 2.3.0
     */
    public fun encode(text: String): String {
        val isPlain = text.all { char -> char in ' '..'~' } && text == text.trim() && !isMarked(text)
        return text.takeIf { isPlain } ?: (PREFIX + Base64.encode(text.encodeToByteArray()) + SUFFIX)
    }

    /**
     * Reads the value of a field.
     *
     * @param value the value.
     * @return the text, or `null` if the value is marked as Base64 and is none, or is no UTF-8.
     * @since 2.3.0
     */
    public fun decodeOrNull(value: String): String? {
        if (!isMarked(value)) return value
        val content = value.removePrefix(PREFIX).removeSuffix(SUFFIX)
        return isolated { Base64.decode(content).decodeToString(throwOnInvalidSequence = true) }.getOrNull()
    }

    private fun isMarked(value: String): Boolean = value.startsWith(PREFIX) && value.endsWith(SUFFIX)
}
