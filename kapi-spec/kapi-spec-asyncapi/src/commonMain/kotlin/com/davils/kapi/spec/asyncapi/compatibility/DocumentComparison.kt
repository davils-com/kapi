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

import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.asyncapi.model.server.Server
import com.davils.kapi.spec.asyncapi.model.server.ServerVariable
import com.davils.kapi.spec.core.compatibility.ChangeLog
import com.davils.kapi.spec.core.compatibility.Comparison
import com.davils.kapi.spec.core.compatibility.ComparisonSettings
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private const val PREFIX: String = "asyncapi"

internal class DocumentComparison(baseline: Document, candidate: Document, settings: ComparisonSettings) {
    private val context: Context =
        Context(baseline = baseline, candidate = candidate, log = ChangeLog(prefix = PREFIX, settings = settings))

    private val entries: Entries = Entries(context)

    private val security: SecurityComparison = SecurityComparison(context)

    private val channelRules: ChannelComparison = ChannelComparison(context)

    fun compare(): Comparison = context.log.compared {
        val before = context.baseline.document
        val after = context.candidate.document
        val servers = Both(before = before.servers, after = after.servers)
        entries.compare(entries = servers, kind = Kind.Servers, common = ::server)
        val channels = Both(before = before.channels, after = after.channels)
        entries.compare(entries = channels, kind = Kind.Channels, common = channelRules::compare)
        val operations = OperationComparison(context)
        operations.compare()
        operations.compareUnused()
        security.schemes()
    }

    private fun server(key: String, servers: Both<Server>) {
        val before = servers.before
        val after = servers.after
        val owners = Both<Element>(before = before, after = after)
        val label = "The server ${shown(key)}"
        val isMoved = before.protocol != after.protocol ||
            before.protocolVersion != after.protocolVersion ||
            before.host != after.host ||
            before.pathname != after.pathname
        if (isMoved) {
            val address = after.protocol + "://" + after.host + after.pathname.orEmpty()
            report(rule = "server-address-changed", message = "$label moves to ${shown(address)}", owners = owners)
        }
        val [boundBefore, boundAfter] = context.resolved(before = before.bindings, after = after.bindings)
        if (boundBefore != boundAfter) {
            report(
                rule = "server-bindings-changed",
                message = "The bindings of $label change",
                owners = owners,
            )
        }
        val requirements = Both(before = before.security, after = after.security)
        security.compare(label = label, requirements = requirements, owners = owners)
        variables(label = label, servers = servers)
    }

    private fun variables(label: String, servers: Both<Server>) {
        val old = servers.before.variables
        val new = servers.after.variables
        val names = OrderedSet(old.keys + new.keys)
        context.log.spend(names.size.toLong())
        names.forEach { name ->
            val before = old[name]?.let { variable -> context.baseline.resolve<ServerVariable>(variable) }
            val after = new[name]?.let { variable -> context.candidate.resolve<ServerVariable>(variable) }
            val values = AllowedValues(before = before?.enumeration.orEmpty(), after = after?.enumeration.orEmpty())
            if (values.isSame) return@forEach
            context.report(
                rule = "server-variable-changed",
                impacts = clientBreaking.takeIf { values.isNarrowed } ?: neitherBreaking,
                message = "The variable ${shown(name)} of $label allows other values",
                before = servers.before,
                after = servers.after,
            )
        }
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

    class Entries(val context: Context) {
        inline fun <reified T : Element> compare(
            entries: Both<Map<String, Referable<T>>>,
            kind: Kind,
            common: (String, Both<T>) -> Unit,
        ) {
            val old = entries.before
            val new = entries.after
            old.forEach { [key, referable] ->
                val before = context.baseline.resolve(referable)
                val found = new[key]
                val after = found?.let { candidate -> context.candidate.resolve(candidate) }
                if (found == null) removed(kind = kind, key = key, element = before)
                if (before != null && after != null) common(key, Both(before = before, after = after))
            }
            new.forEach { [key, referable] ->
                if (key !in old) added(kind = kind, key = key, element = context.candidate.resolve(referable))
            }
        }

        fun removed(kind: Kind, key: String, element: Element?) {
            context.report(
                rule = "${kind.word}-removed",
                impacts = kind.removal,
                message = "The ${kind.word} ${shown(key)} is removed",
                before = element,
                after = null,
            )
        }

        fun added(kind: Kind, key: String, element: Element?) {
            context.report(
                rule = "${kind.word}-added",
                impacts = kind.addition,
                message = "The ${kind.word} ${shown(key)} is added",
                before = null,
                after = element,
            )
        }
    }
}
