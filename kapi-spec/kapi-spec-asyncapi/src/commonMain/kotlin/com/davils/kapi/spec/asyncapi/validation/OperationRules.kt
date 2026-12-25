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

import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.diagnostic.shown
import com.davils.kapi.spec.asyncapi.model.channel.Channel
import com.davils.kapi.spec.asyncapi.model.operation.Operation
import com.davils.kapi.spec.asyncapi.model.operation.OperationReply
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.violation.ViolationCode

private const val CHANNELS: String = "channels"

internal object OperationRules {
    private val operationFinding: Pair<ViolationCode, String> =
        DiagnosticCodes.OPERATION_MESSAGE_NOT_IN_CHANNEL to "The operation"

    private val replyFinding: Pair<ViolationCode, String> =
        DiagnosticCodes.REPLY_MESSAGE_NOT_IN_CHANNEL to "The reply"

    fun check(scope: RuleScope) {
        placements(scope)
        scope.all<Operation>().forEach { operation ->
            val channel = operation.channel
            channel?.let { declared ->
                messages(
                    scope = scope,
                    channel = declared,
                    messages = operation.messages,
                    finding = operationFinding,
                )
            }
        }
        scope.all<OperationReply>().forEach { reply -> reply(scope, reply) }
    }

    private fun placements(scope: RuleScope) {
        val operations = scope.document.operations.values
            .filterIsInstance<Referable.Inline<Operation>>()
            .map(Referable.Inline<Operation>::value)
        val channels = operations.mapNotNull(Operation::channel)
        channels.forEach { channel -> placement(scope, "An operation of the document", channel) }
        val replies = operations.mapNotNull { operation -> scope.resolve(operation.reply) }
        val answered = replies.mapNotNull(OperationReply::channel)
        val resolved = answered.filter { channel -> channel.target in scope.document.targets }
        resolved.forEach { channel -> placement(scope, "The reply of an operation of the document", channel) }
    }

    private fun placement(scope: RuleScope, subject: String, channel: Reference) {
        val target = channel.target
        val tokens = target.pointer.tokens
        val isRootChannel = tokens.size == 2 && tokens.first() == CHANNELS && tokens.last() in scope.document.channels
        if (target.document == scope.root && isRootChannel) return
        val message = "$subject names ${shown(channel.text)}, which is no channel of the root channels"
        scope.report(DiagnosticCodes.OPERATION_CHANNEL_PLACEMENT, message, channel.location)
    }

    private fun reply(scope: RuleScope, reply: OperationReply) {
        val channel = reply.channel ?: return
        messages(scope = scope, channel = channel, messages = reply.messages, finding = replyFinding)
        val resolved = scope.document.targets[channel.target] as? Channel
        val address = resolved?.address
        if (reply.address == null || address == null) return
        val message = "The reply has an address, so its channel must not have one, but it has ${shown(address)}"
        scope.report(DiagnosticCodes.REPLY_ADDRESS_CONFLICT, message, reply)
    }

    private fun messages(
        scope: RuleScope,
        channel: Reference,
        messages: List<Reference>,
        finding: Pair<ViolationCode, String>,
    ) {
        val resolved = scope.document.targets[channel.target] as? Channel ?: return
        val declared = scope.messagesOf(channel, resolved)
        val strays = messages.filterNot { message -> declared.contains(message) }
        strays.forEach { stray ->
            val message = "${finding.second} names ${shown(stray.text)}, which is no message of its channel " +
                shown(channel.text)
            scope.report(finding.first, message, stray.location)
        }
    }
}
