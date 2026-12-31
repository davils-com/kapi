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

package com.davils.kapi.mcp.protocol.core.internal

import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64

private const val DATA: String = "data"

private const val BLOB: String = "blob"

private const val RESOURCE: String = "resource"

internal object ContentReader {
    private val readers: Map<String?, (JsonObject) -> Content> = mapOf(
        Members.TEXT to ::textOf,
        "image" to ::imageOf,
        "audio" to ::audioOf,
        "resource_link" to ::linkOf,
        RESOURCE to ::embeddedOf,
    )

    fun content(value: JsonElement): Content {
        val members = Reading.objectOf(value, Members.CONTENT)
        val read = readers[Reading.textOrNull(members, Members.TYPE)]
        return requireNotNull(read) { "${Members.TYPE} must name a type of content" }(members)
    }

    fun contents(value: JsonElement?): ResourceContents {
        val members = Reading.objectOf(value, "contents")
        val uri = Reading.textIn(members, Members.URI)
        val mediaType = Reading.textOrNull(members, Members.MEDIA_TYPE)
        val metadata = Reading.metadataIn(members)
        val text = Reading.textOrNull(members, Members.TEXT)
            ?: return ResourceContents.Binary(
                uri = uri,
                bytes = bytesIn(members, BLOB),
                mediaType = mediaType,
                metadata = metadata,
            )
        return ResourceContents.Text(uri = uri, text = text, mediaType = mediaType, metadata = metadata)
    }

    private fun textOf(members: JsonObject): Content = Content.Text(
        text = Reading.textIn(members, Members.TEXT),
        annotations = AnnotationsJson.read(members),
        metadata = Reading.metadataIn(members),
    )

    private fun imageOf(members: JsonObject): Content = Content.Image(
        bytes = bytesIn(members, DATA),
        mediaType = Reading.textIn(members, Members.MEDIA_TYPE),
        annotations = AnnotationsJson.read(members),
        metadata = Reading.metadataIn(members),
    )

    private fun audioOf(members: JsonObject): Content = Content.Audio(
        bytes = bytesIn(members, DATA),
        mediaType = Reading.textIn(members, Members.MEDIA_TYPE),
        annotations = AnnotationsJson.read(members),
        metadata = Reading.metadataIn(members),
    )

    private fun linkOf(members: JsonObject): Content = Content.Link(
        uri = Reading.textIn(members, Members.URI),
        name = Reading.textIn(members, Members.NAME),
        title = Reading.textOrNull(members, Members.TITLE),
        description = Reading.textOrNull(members, Members.DESCRIPTION),
        mediaType = Reading.textOrNull(members, Members.MEDIA_TYPE),
        size = Reading.countIn(members, Members.SIZE),
        annotations = AnnotationsJson.read(members),
        metadata = Reading.metadataIn(members),
    )

    private fun embeddedOf(members: JsonObject): Content = Content.Embedded(
        contents = contents(members[RESOURCE]),
        annotations = AnnotationsJson.read(members),
        metadata = Reading.metadataIn(members),
    )

    private fun bytesIn(members: JsonObject, name: String): ByteString =
        ByteString(Base64.decode(Reading.textIn(members, name)))
}
