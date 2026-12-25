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

package com.davils.kapi.runtime.core.codec

import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val UTF_8: String = "utf-8"

private val limits: Map<String, Char> = mapOf("us-ascii" to '\u007f', "iso-8859-1" to '\u00ff')

/**
 * Writes text in the charset a media type names.
 *
 * Internal to kapi: the codecs of text and of XML share it.
 *
 * @since 2.1.0
 */
@DavilsInternal
public object Charsets {
    /**
     * Writes [text] in [charset].
     *
     * @param text the text.
     * @param charset `utf-8`, `us-ascii` or `iso-8859-1` in lower case, or `null` for UTF-8.
     * @return the bytes.
     * @throws IllegalArgumentException if [charset] is another one or has no code for a character of [text].
     * @since 2.1.0
     */
    public fun encode(text: String, charset: String?): ByteString {
        if (charset == null || charset == UTF_8) return text.encodeToByteString()
        val limit = requireNotNull(limits[charset]) { "The charset $charset is not supported" }
        require(text.all { char -> char <= limit }) { "The charset $charset has no code for a character of the text" }
        return ByteString(ByteArray(text.length) { index -> text[index].code.toByte() })
    }
}
