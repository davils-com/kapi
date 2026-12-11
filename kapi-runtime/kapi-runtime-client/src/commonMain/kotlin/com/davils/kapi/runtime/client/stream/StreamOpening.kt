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

package com.davils.kapi.runtime.client.stream

import com.davils.kapi.runtime.core.response.Headers

/**
 * The head of a response that opened a stream: its status and headers, known before the first chunk of its body.
 *
 * A caller that reads the metadata of a resource and its content in one request, such as the length, the entity tag or
 * the checksum of a download, learns them here before it consumes the body.
 *
 * @property status the status of the response, a success or `101 Switching Protocols`.
 * @property headers the headers of the response; the sensitive ones show as hidden in its text.
 * @since 1.5.0
 */
public class StreamOpening internal constructor(public val status: Int, public val headers: Headers) {
    override fun equals(other: Any?): Boolean =
        other is StreamOpening && status == other.status && headers == other.headers

    override fun hashCode(): Int = status * HASH_FACTOR + headers.hashCode()

    override fun toString(): String = "StreamOpening($status, $headers)"

    private companion object {
        private const val HASH_FACTOR: Int = 31
    }
}
