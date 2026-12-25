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

package com.davils.kapi.spec.asyncapi.compatibility

import com.davils.kapi.spec.asyncapi.model.channel.Channel
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference

internal class ChannelUse(private val key: String, val channel: Channel) {
    val messages: Map<String, Referable<Message>> get() = channel.messages

    val identity: String get() = channel.address?.let { address -> "at $address" } ?: "named $key"

    companion object {
        fun of(side: Side, reference: Reference?): ChannelUse? {
            val channel = reference?.let { found -> side.resolve<Channel>(found) }
            return channel?.let { found -> ChannelUse(key = keyOf(reference), channel = found) }
        }

        fun keyOf(reference: Reference): String {
            val pointer = reference.target.pointer
            return pointer.tokens.lastOrNull().orEmpty()
        }
    }
}
