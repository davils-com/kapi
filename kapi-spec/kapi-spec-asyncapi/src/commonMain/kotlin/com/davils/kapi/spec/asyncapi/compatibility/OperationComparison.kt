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

import com.davils.kapi.spec.asyncapi.model.operation.Operation
import com.davils.kapi.spec.asyncapi.model.operation.OperationAction
import com.davils.kapi.spec.asyncapi.model.operation.OperationReply
import com.davils.kapi.spec.asyncapi.model.operation.ReplyAddress
import com.davils.kapi.spec.asyncapi.resolve
import com.davils.kapi.spec.core.compatibility.Direction
import com.davils.kapi.spec.core.model.Element
import com.davils.kore.core.annotation.DavilsInternal

internal class OperationComparison(private val context: Context) {
    private val entries: DocumentComparison.Entries = DocumentComparison.Entries(context)

    private val security: SecurityComparison = SecurityComparison(context)

    private val messages: MessageComparison = MessageComparison(context)

    fun compare() {
        val operations = Both(
            before = context.baseline.document.operations,
            after = context.candidate.document.operations,
        )
        entries.compare(entries = operations, kind = Kind.Operations, common = ::operation)
    }

    fun compareUnused() {
        val before = Traffic.usedChannels(context.baseline)
        val after = Traffic.usedChannels(context.candidate)
        val new = context.candidate.document.channels
        context.baseline.document.channels.forEach { [key, referable] ->
            val found = new[key]
            if (found == null || (key in before && key in after)) return@forEach
            val old = context.baseline.document.resolve(referable)
            val candidate = context.candidate.document.resolve(found)
            if (old != null && candidate != null) {
                val channels = Both(before = old, after = candidate)
                messages.compareUnused(label = "The channel ${shown(key)}", channels = channels)
            }
        }
    }

    private fun operation(key: String, operations: Both<Operation>) {
        val before = context.effective(context.baseline, operations.before)
        val after = context.effective(context.candidate, operations.after)
        val owners = Both<Element>(before = operations.before, after = operations.after)
        val label = "The operation ${shown(key)}"
        val channels = Both(
            before = ChannelUse.of(context.baseline, before.channel),
            after = ChannelUse.of(context.candidate, after.channel),
        )
        if (before.action != after.action) {
            report(rule = "operation-action-changed", message = "$label changes its action", owners = owners)
        }
        if (channels.before?.identity != channels.after?.identity) {
            report(rule = "operation-channel-changed", message = "$label moves to another channel", owners = owners)
        }
        val [boundBefore, boundAfter] = context.resolved(before = before.bindings, after = after.bindings)
        if (boundBefore != boundAfter) {
            report(
                rule = "operation-bindings-changed",
                message = "The bindings of $label change",
                owners = owners,
            )
        }
        val requirements = Both(before = before.security, after = after.security)
        security.compare(label = label, requirements = requirements, owners = owners)
        val direction = when (after.action) {
            OperationAction.Send -> Direction.Response
            OperationAction.Receive -> Direction.Request
        }
        val traffic = Both(
            before = Traffic(channel = channels.before, references = before.messages),
            after = Traffic(channel = channels.after, references = after.messages),
        )
        messages.compare(label = label, traffic = traffic, owners = owners, direction = direction)
        val answers = when (direction) {
            Direction.Request -> Direction.Response
            Direction.Response -> Direction.Request
        }
        reply(key = key, operations = Both(before = before, after = after), channels = channels, direction = answers)
    }

    private fun reply(key: String, operations: Both<Operation>, channels: Both<ChannelUse?>, direction: Direction) {
        val before = operations.before.reply?.let { reply -> context.baseline.resolve<OperationReply>(reply) }
        val after = operations.after.reply?.let { reply -> context.candidate.resolve<OperationReply>(reply) }
        val isRemoved = operations.before.reply != null && operations.after.reply == null
        val isAdded = operations.before.reply == null && operations.after.reply != null
        if (isRemoved) {
            context.report(
                rule = "reply-removed",
                impacts = direction.widened,
                message = "The operation ${shown(key)} no longer has a reply",
                before = before,
                after = operations.after,
            )
        }
        if (isAdded) {
            context.report(
                rule = "reply-added",
                impacts = direction.narrowed,
                message = "The operation ${shown(key)} now has a reply",
                before = operations.before,
                after = after,
            )
        }
        if (before != null && after != null) {
            val replies = Both(before = before, after = after)
            val label = "The reply of the operation ${shown(key)}"
            replies(label = label, replies = replies, channels = channels, direction = direction)
        }
    }

    private fun replies(
        label: String,
        replies: Both<OperationReply>,
        channels: Both<ChannelUse?>,
        direction: Direction,
    ) {
        val [before, after] = replies
        val owners = Both<Element>(before = before, after = after)
        val old = before.channel?.let { channel -> ChannelUse.of(context.baseline, channel) } ?: channels.before
        val new = after.channel?.let { channel -> ChannelUse.of(context.candidate, channel) } ?: channels.after
        val oldAddress = before.address?.let { address -> context.baseline.resolve<ReplyAddress>(address) }
        val newAddress = after.address?.let { address -> context.candidate.resolve<ReplyAddress>(address) }
        val isMoved = before.channel != null || after.channel != null
        if (isMoved && old?.identity != new?.identity) {
            report(rule = "reply-channel-changed", message = "$label moves to another channel", owners = owners)
        }
        if (oldAddress?.expression != newAddress?.expression) {
            report(rule = "reply-address-changed", message = "$label goes to another address", owners = owners)
        }
        val traffic = Both(
            before = Traffic(channel = old, references = before.messages),
            after = Traffic(channel = new, references = after.messages),
        )
        messages.compare(label = label, traffic = traffic, owners = owners, direction = direction)
    }

    private fun report(rule: String, message: String, owners: Both<Element>) {
        context.report(
            rule = rule,
            impacts = bothBreaking,
            message = message,
            before = owners.before,
            after = owners.after,
        )
    }
}
