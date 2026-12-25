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
import com.davils.kapi.spec.asyncapi.model.channel.Parameter
import com.davils.kapi.spec.core.compatibility.Impact
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class ChannelComparison(private val context: Context) {
    fun compare(key: String, channels: Both<Channel>) {
        val before = channels.before
        val after = channels.after
        val label = "The channel ${shown(key)}"
        if (before.address != after.address) {
            val message = "$label moves to ${shown(after.address.orEmpty())}"
            report(rule = "channel-address-changed", message = message, owners = channels)
        }
        val [boundBefore, boundAfter] = context.resolved(before = before.bindings, after = after.bindings)
        if (boundBefore != boundAfter) {
            val message = "The bindings of $label change"
            report(rule = "channel-bindings-changed", message = message, owners = channels)
        }
        parameters(label = label, channels = channels)
        servers(label = label, channels = channels)
    }

    private fun parameters(label: String, channels: Both<Channel>) {
        val old = channels.before.parameters
        val new = channels.after.parameters
        val names = OrderedSet(old.keys + new.keys)
        context.log.spend(names.size.toLong())
        names.forEach { name ->
            val before = old[name]?.let { parameter -> context.baseline.resolve<Parameter>(parameter) }
            val after = new[name]?.let { parameter -> context.candidate.resolve<Parameter>(parameter) }
            val values = AllowedValues(before = before?.enumeration.orEmpty(), after = after?.enumeration.orEmpty())
            val subject = "The parameter ${shown(name)} of $label"
            if (!values.isSame) {
                val impacts = clientBreaking.takeIf { values.isNarrowed && !values.isWidened }
                val widened = providerBreaking.takeIf { !values.isNarrowed }
                val message = "$subject allows other values"
                parameter(impacts = impacts ?: widened ?: bothBreaking, message = message, owners = channels)
            }
            if (before?.default != after?.default) {
                parameter(impacts = bothBreaking, message = "$subject has another default", owners = channels)
            }
            if (before?.expression != after?.expression) {
                parameter(impacts = bothBreaking, message = "$subject is read from another place", owners = channels)
            }
        }
    }

    private fun servers(label: String, channels: Both<Channel>) {
        val before = serversOf(side = context.baseline, channel = channels.before)
        val after = serversOf(side = context.candidate, channel = channels.after)
        context.log.spend((before.size + after.size).toLong())
        val removed = before.filter { name -> name !in after && name in context.candidate.document.servers }
        val added = after.filter { name -> name !in before && name in context.baseline.document.servers }
        removed.forEach { name ->
            context.report(
                rule = "channel-server-removed",
                impacts = clientBreaking,
                message = "$label is no longer available on the server ${shown(name)}",
                before = channels.before,
                after = channels.after,
            )
        }
        added.forEach { name ->
            context.report(
                rule = "channel-server-added",
                impacts = neitherBreaking,
                message = "$label is now also available on the server ${shown(name)}",
                before = channels.before,
                after = channels.after,
            )
        }
    }

    private fun serversOf(side: Side, channel: Channel): Set<String> {
        val named = channel.servers.map(ChannelUse::keyOf)
        return OrderedSet(named.ifEmpty { side.document.servers.keys })
    }

    private fun parameter(impacts: Pair<Impact, Impact>, message: String, owners: Both<Channel>) {
        context.report(
            rule = "channel-parameter-changed",
            impacts = impacts,
            message = message,
            before = owners.before,
            after = owners.after,
        )
    }

    private fun report(rule: String, message: String, owners: Both<Channel>) {
        context.report(
            rule = rule,
            impacts = bothBreaking,
            message = message,
            before = owners.before,
            after = owners.after,
        )
    }
}
