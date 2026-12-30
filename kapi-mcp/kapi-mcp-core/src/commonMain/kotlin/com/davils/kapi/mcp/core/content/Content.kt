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
 * One part of what a tool returns or a message of a prompt says. A model reads it, so content that came from somewhere
 * else can carry instructions to the model; a client must treat it as data. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface Content {
    /**
     * How a client may treat the content.
     *
     * @since 2.3.0
     */
    public val annotations: Annotations

    /**
     * What the protocol calls `_meta`: data beside the content, empty by default.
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
        public val text: String,
        override val annotations: Annotations = Annotations.EMPTY,
        override val metadata: JsonObject = JsonSize.EMPTY,
    ) : Content {
        private val fields: List<Any?> get() = listOf(text, annotations, metadata)

        override fun equals(other: Any?): Boolean = other is Text && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Text(${text.length} characters)"
    }

    /**
     * A picture.
     *
     * @property bytes the bytes of the picture.
     * @property mediaType the media type, such as `image/png`.
     * @since 2.3.0
     */
    public class Image(
        public val bytes: ByteString,
        public val mediaType: String,
        override val annotations: Annotations = Annotations.EMPTY,
        override val metadata: JsonObject = JsonSize.EMPTY,
    ) : Content {
        private val fields: List<Any?> get() = listOf(bytes, mediaType, annotations, metadata)

        override fun equals(other: Any?): Boolean = other is Image && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Image(${SafeText.text(mediaType)}, ${bytes.size} bytes)"
    }

    /**
     * A sound.
     *
     * @property bytes the bytes of the sound.
     * @property mediaType the media type, such as `audio/wav`.
     * @since 2.3.0
     */
    public class Audio(
        public val bytes: ByteString,
        public val mediaType: String,
        override val annotations: Annotations = Annotations.EMPTY,
        override val metadata: JsonObject = JsonSize.EMPTY,
    ) : Content {
        private val fields: List<Any?> get() = listOf(bytes, mediaType, annotations, metadata)

        override fun equals(other: Any?): Boolean = other is Audio && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Audio(${SafeText.text(mediaType)}, ${bytes.size} bytes)"
    }

    /**
     * A link to a resource a client can read on its own.
     *
     * @property uri the URI of the resource.
     * @property name the name of the resource.
     * @property title the title of the resource for people, or `null`.
     * @property description what the resource holds, or `null`.
     * @property mediaType the media type, or `null`.
     * @property size the size in bytes, or `null` if unknown.
     * @since 2.3.0
     */
    public class Link(
        public val uri: String,
        public val name: String,
        public val title: String? = null,
        public val description: String? = null,
        public val mediaType: String? = null,
        public val size: Long? = null,
        override val annotations: Annotations = Annotations.EMPTY,
        override val metadata: JsonObject = JsonSize.EMPTY,
    ) : Content {
        private val fields: List<Any?>
            get() = listOf(uri, name, title, description, mediaType, size, annotations, metadata)

        override fun equals(other: Any?): Boolean = other is Link && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Link(${SafeText.quoted(uri)})"
    }

    /**
     * The contents of a resource, carried along instead of linked.
     *
     * @property contents the contents.
     * @since 2.3.0
     */
    public class Embedded(
        public val contents: ResourceContents,
        override val annotations: Annotations = Annotations.EMPTY,
        override val metadata: JsonObject = JsonSize.EMPTY,
    ) : Content {
        private val fields: List<Any?> get() = listOf(contents, annotations, metadata)

        override fun equals(other: Any?): Boolean = other is Embedded && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Embedded($contents)"
    }
}
