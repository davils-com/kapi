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

package com.davils.kapi.mcp.core.content

import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.JsonObject

/**
 * The contents of a resource, text or bytes. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface ResourceContents {
    /**
     * The URI of what was read, which may lie below the URI that was asked for, such as a file of a directory.
     *
     * @since 2.3.0
     */
    public val uri: String

    /**
     * The media type, or `null`.
     *
     * @since 2.3.0
     */
    public val mediaType: String?

    /**
     * What the protocol calls `_meta`: data beside the contents, empty by default.
     *
     * @since 2.3.0
     */
    public val metadata: JsonObject

    /**
     * Text.
     *
     * @property text the text.
     * @since 2.3.0
     */
    public class Text(
        override val uri: String,
        public val text: String,
        override val mediaType: String? = null,
        override val metadata: JsonObject = JsonSize.EMPTY,
    ) : ResourceContents {
        private val fields: List<Any?> get() = listOf(uri, text, mediaType, metadata)

        override fun equals(other: Any?): Boolean = other is Text && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Text(${SafeText.quoted(uri)}, ${text.length} characters)"
    }

    /**
     * Bytes.
     *
     * @property bytes the bytes.
     * @since 2.3.0
     */
    public class Binary(
        override val uri: String,
        public val bytes: ByteString,
        override val mediaType: String? = null,
        override val metadata: JsonObject = JsonSize.EMPTY,
    ) : ResourceContents {
        private val fields: List<Any?> get() = listOf(uri, bytes, mediaType, metadata)

        override fun equals(other: Any?): Boolean = other is Binary && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Binary(${SafeText.quoted(uri)}, ${bytes.size} bytes)"
    }
}
