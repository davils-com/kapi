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

package com.davils.kapi.spec.asyncapi.validation

import com.davils.kapi.spec.asyncapi.model.channel.Channel
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private const val MESSAGES: String = "messages"

internal class ChannelMessages(
    private val scope: RuleScope,
    private val channel: Target,
    messages: Channel,
) {
    private val keys: Set<String> = OrderedSet(messages.messages.keys)

    private val referred: Set<Target> = OrderedSet(
        messages.messages.values
            .filterIsInstance<Referable.Referenced>()
            .map { referable -> referable.reference.target },
    )

    private val declared: List<Message> by lazy { messages.messages.values.mapNotNull(scope::resolve) }

    fun contains(message: Reference): Boolean {
        val target = message.target
        val prefix = target.pointer.parent
        val isInChannel = target.document == channel.document && prefix == channel.pointer.child(MESSAGES)
        val isPlaced = isInChannel && target.pointer.last.orEmpty() in keys
        return isPlaced || target in referred || isSame(message)
    }

    private fun isSame(message: Reference): Boolean {
        val target = scope.document.targets[message.target] as? Message ?: return false
        scope.budget.spend(1L + declared.size)
        return target in declared
    }
}
