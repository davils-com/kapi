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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.protocol.core.internal.AnnotationsJson
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.filled
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.io.encoding.Base64

private const val DATA: String = "data"

/**
 * Writes the content of answers the way the Model Context Protocol sends it.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ContentJson {
    /**
     * Writes a part of an answer.
     *
     * @param content the part.
     * @return the part as JSON, with bytes in Base64.
     * @since 2.3.0
     */
    public fun write(content: Content): JsonObject = buildJsonObject {
        when (content) {
            is Content.Text -> text(content)
            is Content.Image -> bytes("image", content.bytes, content.mediaType)
            is Content.Audio -> bytes("audio", content.bytes, content.mediaType)
            is Content.Link -> link(content)
            is Content.Embedded -> embedded(content)
        }
        filled(Members.ANNOTATIONS, AnnotationsJson.write(content.annotations))
        filled(Members.META, content.metadata)
    }

    /**
     * Writes the contents of a resource.
     *
     * @param contents the contents.
     * @return the contents as JSON, with bytes in Base64.
     * @since 2.3.0
     */
    public fun write(contents: ResourceContents): JsonObject = buildJsonObject {
        text(name = Members.URI, value = contents.uri)
        text(name = Members.MEDIA_TYPE, value = contents.mediaType)
        when (contents) {
            is ResourceContents.Text -> text(name = Members.TEXT, value = contents.text)
            is ResourceContents.Binary -> text(name = "blob", value = encoded(contents.bytes))
        }
        filled(Members.META, contents.metadata)
    }

    private fun JsonObjectBuilder.text(content: Content.Text) {
        text(name = Members.TYPE, value = Members.TEXT)
        text(name = Members.TEXT, value = content.text)
    }

    private fun JsonObjectBuilder.bytes(type: String, bytes: ByteString, mediaType: String) {
        text(name = Members.TYPE, value = type)
        text(name = DATA, value = encoded(bytes))
        text(name = Members.MEDIA_TYPE, value = mediaType)
    }

    private fun JsonObjectBuilder.link(content: Content.Link) {
        text(name = Members.TYPE, value = "resource_link")
        text(name = Members.URI, value = content.uri)
        text(name = Members.NAME, value = content.name)
        text(name = Members.TITLE, value = content.title)
        text(name = Members.DESCRIPTION, value = content.description)
        text(name = Members.MEDIA_TYPE, value = content.mediaType)
        content.size?.let { size -> put(Members.SIZE, JsonPrimitive(size)) }
    }

    private fun JsonObjectBuilder.embedded(content: Content.Embedded) {
        text(name = Members.TYPE, value = "resource")
        put("resource", write(content.contents))
    }

    private fun encoded(bytes: ByteString): String = Base64.encode(bytes.toByteArray())
}
