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

package com.davils.kapi.runtime.core.wire

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.Serializable

private const val NO_NAME: String = "unnamed"

/**
 * A file sent as a part of `multipart/form-data` or as a body of its own, with the name and the media type the sender
 * gave it.
 *
 * The [filename] is what the sender wrote and may be a path that climbs out of a directory: store a file under
 * [safeFilename], or better under a name of your own. Inside a JSON or CBOR document a file is written as Base64 by
 * [FilePartSerializer], which carries only its content. A file part is immutable; [toString] shows its size and
 * never its content.
 *
 * @property content the bytes of the file.
 * @property filename the file name the sender gave, or `null`.
 * @property contentType the media type the sender gave, or `null`.
 * @param headers the other header fields of the part. They have no effect: `multipart/form-data` knows none by RFC 7578
 * §4.8, so no client sends them and no server reads them.
 * @since 1.0.0
 */
@Serializable(with = FilePartSerializer::class)
public class FilePart(
    public val content: ByteString,
    public val filename: String? = null,
    public val contentType: String? = null,
    headers: Map<String, List<String>> = emptyMap(),
) {
    private val fields: Map<String, List<String>> = headers.toMap()

    /**
     * The other header fields the part was made with, copied then.
     *
     * They have no effect: RFC 7578 §4.8 allows no other header fields in a part of `multipart/form-data`, so the
     * client does not send them, and the server does not read those of a request.
     *
     * @since 1.0.0
     */
    @Deprecated("A part of multipart/form-data has no other header fields; they are neither sent nor read")
    public val headers: Map<String, List<String>> get() = fields

    /**
     * The name to store the file under, the same on every platform, or `null` if nothing usable is left, such as for
     * `..`, `D:..` or `CON`.
     *
     * It is the last segment of [filename] after every slash, backslash and colon, without control characters, blanks
     * around it and dots at its end, and never a name Windows reserves for a device, with or without an extension.
     *
     * @since 1.0.0
     */
    public val safeFilename: String? get() = filename?.let(FileNames::safeOrNull)

    private val identity: List<Any?> get() = listOf(content, filename, contentType, fields)

    override fun equals(other: Any?): Boolean = other is FilePart && identity == other.identity

    override fun hashCode(): Int = identity.hashCode()

    override fun toString(): String {
        val name = SafeText.text(filename ?: NO_NAME)
        val type = SafeText.text(contentType ?: NO_NAME)
        return "FilePart(${content.size} bytes, filename=$name, contentType=$type)"
    }
}
