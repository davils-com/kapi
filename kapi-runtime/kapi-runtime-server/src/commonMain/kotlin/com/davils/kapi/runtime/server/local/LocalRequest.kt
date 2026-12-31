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
import com.davils.kore.core.text.SafeText
import kotlinx.io.bytestring.ByteString

/**
 * A request that never left the process. Immutable.
 *
 * @property operation the name of the operation.
 * @property method the HTTP method.
 * @property path the path without its query, percent-encoded.
 * @property rawQuery the query as it is sent, or `null`.
 * @param headers the header fields, among them the media type of the body and never a credential.
 * @property body the body.
 * @since 2.3.0
 */
@DavilsInternal
public class LocalRequest(
    public val operation: String,
    public val method: String,
    public val path: String,
    public val rawQuery: String? = null,
    headers: List<Pair<String, String>> = emptyList(),
    public val body: ByteString = ByteString(),
) {
    /**
     * The header fields.
     *
     * @since 2.3.0
     */
    public val headers: List<Pair<String, String>> = headers.immutableList()

    override fun toString(): String = "LocalRequest($method, ${SafeText.quoted(operation)})"
}
