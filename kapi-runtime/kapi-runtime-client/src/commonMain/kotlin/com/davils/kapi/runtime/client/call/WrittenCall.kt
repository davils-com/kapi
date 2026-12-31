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

package com.davils.kapi.runtime.client.call

import com.davils.kapi.runtime.client.internal.QueryText
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlinx.io.bytestring.ByteString

private const val ACCEPT: String = "Accept"

private const val COOKIE: String = "Cookie"

private const val CONTENT_TYPE: String = "Content-Type"

private const val IDEMPOTENCY_KEY: String = "Idempotency-Key"

private const val ORIGIN: String = "http://localhost"

/**
 * A [Call] as HTTP would carry it, for whoever carries it another way. Immutable.
 *
 * @property method the HTTP method.
 * @property path the path without its query, percent-encoded.
 * @property rawQuery the query as it is sent, or `null` if there is none.
 * @param headers the header fields, among them the cookies and the media type of the body.
 * @property content the body, empty if there is none.
 * @since 2.3.0
 */
@DavilsInternal
public class WrittenCall private constructor(
    public val method: String,
    public val path: String,
    public val rawQuery: String?,
    headers: List<Pair<String, String>>,
    public val content: ByteString,
) {
    /**
     * The header fields, among them the cookies and the media type of the body.
     *
     * @since 2.3.0
     */
    public val headers: List<Pair<String, String>> = headers.immutableList()

    override fun toString(): String = "WrittenCall($method, ${SafeText.text(path)})"

    /**
     * Writes calls.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Writes a call, wherever it is headed.
         *
         * @param call the call.
         * @return the call as HTTP would carry it, or `null` if it streams its body, opens a channel or could not be
         * put together.
         * @since 2.3.0
         */
        public fun ofOrNull(call: Call): WrittenCall? {
            if (!call.isReplayable || call.refusal != null) return null
            val target = QueryText.built(ORIGIN + call.path, call).removePrefix(ORIGIN)
            return WrittenCall(
                method = call.method,
                path = target.substringBefore('?'),
                rawQuery = target.substringAfter('?', "").takeIf { '?' in target },
                headers = headersOf(call),
                content = call.body?.content ?: ByteString(),
            )
        }

        private fun headersOf(call: Call): List<Pair<String, String>> {
            val cookies = call.cookies.joinToString("; ") { cookie -> cookie.name + "=" + cookie.value }
            val own = call.headers.map { entry -> entry.name to entry.value }
            return own +
                listOfNotNull(
                    call.idempotencyKey?.let { key -> IDEMPOTENCY_KEY to key.toString() },
                    (COOKIE to cookies).takeIf { cookies.isNotEmpty() },
                    (ACCEPT to call.accept.joinToString(", ")).takeIf { call.accept.isNotEmpty() },
                    call.body?.let { body -> CONTENT_TYPE to body.contentType.toString() },
                )
        }
    }
}
