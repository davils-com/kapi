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

package com.davils.kapi.runtime.server.channel

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlinx.serialization.KSerializer

private const val TEXT: String = "text"

private const val JSON: String = "json"

/**
 * How the messages of one direction of a channel are written and read: their serializer and the media type of the
 * `contentType` of AsyncAPI 3, whose codec among the codecs of the server writes and reads them.
 *
 * A message of a textual media type, such as `application/json` or `text/plain`, travels in a text frame, every other
 * one, such as `application/cbor`, in a binary frame; a message is read from either kind of frame. A codec is
 * immutable.
 *
 * A message the server receives is checked before the service sees it: one that is [Validatable] by itself, and any
 * other one by [rule]. A message that breaks a rule closes the channel with
 * [ChannelSession.INVALID_PAYLOAD], like one that cannot be decoded.
 *
 * @param T the type of the messages.
 * @property serializer the serializer of a message.
 * @property mediaType the media type of a message; `application/json` by default.
 * @property rule the rules of the schema a message that is received must keep, such as `maxItems` of a list, which
 * report through [ValidationScope.fail], or `null` for none.
 * @since 1.0.0
 */
public class MessageCodec<T>(
    public val serializer: KSerializer<T>,
    public val mediaType: MediaType,
    public val rule: (ValidationScope.(T) -> Unit)?,
) {
    /**
     * Whether a message travels in a text frame.
     *
     * @since 1.0.0
     */
    public val isText: Boolean get() = mediaType.type == TEXT || mediaType.subtype == JSON || mediaType.suffix == JSON

    private val parts: List<Any> get() = listOfNotNull(serializer, mediaType, rule)

    /**
     * Makes a codec whose messages keep no rule but their own.
     *
     * @param serializer the serializer of a message.
     * @param mediaType the media type of a message; `application/json` by default.
     * @since 1.0.0
     */
    public constructor(serializer: KSerializer<T>, mediaType: MediaType = MediaType.Json) :
        this(serializer = serializer, mediaType = mediaType, rule = null)

    override fun equals(other: Any?): Boolean = other is MessageCodec<*> && parts == other.parts

    override fun hashCode(): Int = parts.hashCode()

    override fun toString(): String = "MessageCodec(${serializer.descriptor.serialName}, $mediaType)"
}
