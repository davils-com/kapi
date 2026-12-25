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

import com.davils.kapi.spec.asyncapi.model.channel.Channel
import com.davils.kapi.spec.asyncapi.model.message.CorrelationId
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.core.compatibility.Direction
import com.davils.kapi.spec.core.compatibility.Impact
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kore.core.annotation.DavilsInternal

internal class MessageComparison(private val context: Context) {
    fun compare(label: String, traffic: Both<Traffic>, owners: Both<Element>, direction: Direction) {
        val flow = Flow(
            label = label,
            owners = owners,
            directions = listOf(direction),
            removal = direction.narrowed,
            addition = direction.widened,
        )
        messages(flow = flow, old = traffic.before.messages, new = traffic.after.messages)
    }

    fun compareUnused(label: String, channels: Both<Channel>) {
        val flow = Flow(
            label = label,
            owners = Both(before = channels.before, after = channels.after),
            directions = Direction.entries,
            removal = bothBreaking,
            addition = bothBreaking,
        )
        messages(flow = flow, old = channels.before.messages, new = channels.after.messages)
    }

    private fun messages(flow: Flow, old: Map<String, Referable<Message>>, new: Map<String, Referable<Message>>) {
        context.log.spend((old.size + new.size).toLong())
        old.forEach { [key, referable] ->
            val before = context.baseline.resolve<Message>(referable)
            val found = new[key]
            val after = found?.let { candidate -> context.candidate.resolve<Message>(candidate) }
            if (found == null) {
                context.report(
                    rule = "message-removed",
                    impacts = flow.removal,
                    message = "${flow.label} no longer carries the message ${shown(key)}",
                    before = before,
                    after = flow.owners.after,
                )
            }
            if (before != null && after != null) {
                val messages = Both(before = before, after = after)
                message(label = "The message ${shown(key)}", messages = messages, directions = flow.directions)
            }
        }
        new.forEach { [key, referable] ->
            if (key in old) return@forEach
            context.report(
                rule = "message-added",
                impacts = flow.addition,
                message = "${flow.label} now also carries the message ${shown(key)}",
                before = flow.owners.before,
                after = context.candidate.resolve<Message>(referable),
            )
        }
    }

    private fun message(label: String, messages: Both<Message>, directions: List<Direction>) {
        val before = context.effective(context.baseline, messages.before)
        val after = context.effective(context.candidate, messages.after)
        val typeBefore = before.contentType ?: context.baseline.document.defaultContentType
        val typeAfter = after.contentType ?: context.candidate.document.defaultContentType
        if (typeBefore != typeAfter) {
            val message = "$label changes its content type"
            report(rule = "message-content-type-changed", message = message, owners = messages)
        }
        val [boundBefore, boundAfter] = context.resolved(before = before.bindings, after = after.bindings)
        if (boundBefore != boundAfter) {
            report(rule = "message-bindings-changed", message = "The bindings of $label change", owners = messages)
        }
        correlation(label = label, messages = Both(before = before, after = after), owners = messages)
        directions.forEach { direction ->
            context.schemas(before = before.payload, after = after.payload, direction = direction)
            context.schemas(before = before.headers, after = after.headers, direction = direction)
        }
    }

    private fun correlation(label: String, messages: Both<Message>, owners: Both<Message>) {
        val before = messages.before.correlationId?.let { id -> context.baseline.resolve<CorrelationId>(id) }
        val after = messages.after.correlationId?.let { id -> context.candidate.resolve<CorrelationId>(id) }
        if (before?.expression == after?.expression) return
        val message = "$label carries its correlation id in another place"
        report(rule = "message-correlation-changed", message = message, owners = owners)
    }

    private fun report(rule: String, message: String, owners: Both<Message>) {
        context.report(
            rule = rule,
            impacts = bothBreaking,
            message = message,
            before = owners.before,
            after = owners.after,
        )
    }

    private data class Flow(
        val label: String,
        val owners: Both<Element>,
        val directions: List<Direction>,
        val removal: Pair<Impact, Impact>,
        val addition: Pair<Impact, Impact>,
    )
}
