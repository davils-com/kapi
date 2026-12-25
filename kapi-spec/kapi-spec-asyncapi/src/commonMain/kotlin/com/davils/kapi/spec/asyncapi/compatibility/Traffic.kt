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

package com.davils.kapi.spec.asyncapi.compatibility

import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.asyncapi.model.operation.Operation
import com.davils.kapi.spec.asyncapi.resolve
import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class Traffic(channel: ChannelUse?, references: List<Reference>) {
    val messages: Map<String, Referable<Message>> by lazy {
        val named = references.associateKeyed { reference ->
            ChannelUse.keyOf(reference) to Referable.Referenced(reference)
        }
        named.takeIf { found -> found.isNotEmpty() } ?: channel?.messages.orEmpty()
    }

    companion object {
        fun usedChannels(side: Side): Set<String> {
            val document = side.document
            val operations = document.operations.values.mapNotNull { operation -> document.resolve(operation) }
            val channels = operations.flatMap { operation -> channelsOf(side, operation) }
            return OrderedSet(channels.map(ChannelUse::keyOf))
        }

        private fun channelsOf(side: Side, operation: Operation): List<Reference> {
            val reply = operation.reply?.let { found -> side.document.resolve(found) }
            return listOfNotNull(operation.channel, reply?.channel)
        }
    }
}
