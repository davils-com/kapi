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

package com.davils.kapi.runtime.server.local

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import kotlinx.io.bytestring.ByteString

/**
 * The answer of an operation that ran inside the process, with its body in memory. Immutable.
 *
 * @property status the HTTP status.
 * @param headers the names and the values of the headers.
 * @property content the body, empty if there is none.
 * @since 2.3.0
 */
@DavilsInternal
public class LocalReply(
    public val status: Int,
    headers: List<Pair<String, String>> = emptyList(),
    public val content: ByteString = ByteString(),
) {
    /**
     * The names and the values of the headers, `Content-Type` included if there is a body.
     *
     * @since 2.3.0
     */
    public val headers: List<Pair<String, String>> = headers.immutableList()

    /**
     * Returns the status and the size of the body, never a value.
     *
     * @return such as `LocalReply(200, 12 bytes)`.
     * @since 2.3.0
     */
    override fun toString(): String = "LocalReply($status, ${content.size} bytes)"
}
