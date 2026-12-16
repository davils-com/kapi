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

package com.davils.kapi.runtime.core.coding

import com.davils.kompress.core.Compression
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.brotli.Brotli as BrotliFormat
import com.davils.kompress.deflate.Zlib as ZlibFormat
import com.davils.kompress.gzip.Gzip as GzipFormat

/**
 * A content coding of HTTP by RFC 9110 §8.4.1 that kapi reads and writes with kompress, on every target: `gzip`,
 * `deflate` and `br`.
 *
 * `deflate` is the zlib format of RFC 1950, as HTTP defines it, never raw deflate. Decoding is bounded by
 * [DecompressionLimits] of kompress: the bytes it produces, the ratio of produced to consumed bytes beyond a grace of
 * one mebibyte, the size of metadata and of the window; a body that breaks a limit, is truncated, corrupt or carries
 * trailing data is refused, never cut.
 *
 * @property token the token of the coding in `Content-Encoding` and `Accept-Encoding`.
 * @since 2.0.0
 */
public enum class ContentCoding(public val token: String) {
    /**
     * The gzip format of RFC 1952.
     *
     * @since 2.0.0
     */
    Gzip("gzip"),

    /**
     * The zlib format of RFC 1950, which HTTP calls `deflate`.
     *
     * @since 2.0.0
     */
    Deflate("deflate"),

    /**
     * Brotli of RFC 7932.
     *
     * @since 2.0.0
     */
    Brotli("br"),
    ;

    internal fun compression(limits: DecompressionLimits): Compression = when (this) {
        Gzip -> GzipFormat(limits = limits)
        Deflate -> ZlibFormat(limits = limits)
        Brotli -> BrotliFormat(limits = limits)
    }

    /**
     * Finds a content coding by its token.
     *
     * @since 2.0.0
     */
    public companion object {
        private const val LEGACY_GZIP: String = "x-gzip"

        /**
         * Every coding, joined for an `Accept-Encoding` field: `gzip, deflate, br`.
         *
         * @since 2.0.0
         */
        public val ACCEPTED: String = entries.joinToString(", ", transform = ContentCoding::token)

        /**
         * Returns the coding [token] names, without regard to case and blanks around it; `x-gzip` names [Gzip].
         *
         * @param token the token, such as a value of `Content-Encoding`.
         * @return the coding, or `null` for `identity`, a list of codings or a coding kapi does not read.
         * @since 2.0.0
         */
        public fun of(token: String): ContentCoding? {
            val name = token.trim().lowercase()
            if (name == LEGACY_GZIP) return Gzip
            return entries.firstOrNull { coding -> coding.token == name }
        }
    }
}
