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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.server.Server
import com.davils.kapi.spec.openapi.model.server.ServerVariable
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private const val ROOT: String = "/"

internal class ServerComparison(private val context: Context) {
    fun document() {
        val old = keyed(context.baseline.document.servers)
        val new = keyed(context.candidate.document.servers)
        compare(owner = "", old = old, new = new)
    }

    fun operation(name: String, paths: Both<Path>, operations: Both<Operation>) {
        val before = own(paths.before, operations.before)
        val after = own(paths.after, operations.after)
        if (before.isEmpty() && after.isEmpty()) return
        val old = before.ifEmpty { context.baseline.document.servers }
        val new = after.ifEmpty { context.candidate.document.servers }
        context.spend(old.size + new.size)
        compare(owner = " of $name", old = effective(old), new = effective(new))
    }

    private fun own(path: Path, operation: Operation): List<Server> = operation.servers.ifEmpty { path.item.servers }

    private fun effective(servers: List<Server>): Map<String, Entry> =
        keyed(servers).ifEmpty { mapOf(ROOT to Entry(server = null)) }

    private fun keyed(servers: List<Server>): Map<String, Entry> =
        servers.associateKeyed { server -> server.url to Entry(server) }

    private fun compare(owner: String, old: Map<String, Entry>, new: Map<String, Entry>) {
        old.forEach { [url, entry] ->
            if (url in new) return@forEach
            context.report(
                rule = "server-removed",
                impacts = clientBreaking,
                message = "The server ${shown(url)}$owner is removed",
                before = entry.server,
                after = null,
            )
        }
        new.forEach { [url, entry] ->
            if (url in old) return@forEach
            context.report(
                rule = "server-added",
                impacts = neitherBreaking,
                message = "The server ${shown(url)}$owner is added",
                before = null,
                after = entry.server,
            )
        }
        old.forEach { [url, entry] ->
            val before = entry.server
            val after = new[url]?.server
            if (before != null && after != null) variables("${shown(url)}$owner", Both(before = before, after = after))
        }
    }

    private fun variables(label: String, servers: Both<Server>) {
        val old = servers.before.variables
        val new = servers.after.variables
        context.spend(old.size + new.size)
        new.forEach { [name, variable] ->
            val before = old[name]
            if (before == null || allowed(before) == allowed(variable)) return@forEach
            val impacts = clientBreaking.takeIf { isNarrowed(before, variable) } ?: neitherBreaking
            context.report(
                rule = "server-variable-changed",
                impacts = impacts,
                message = "The variable ${shown(name)} of the server $label allows other values",
                before = servers.before,
                after = servers.after,
            )
        }
    }

    private fun isNarrowed(before: ServerVariable, after: ServerVariable): Boolean {
        val old = allowed(before)
        val new = allowed(after)
        return new.isNotEmpty() && (old.isEmpty() || old.any { value -> value !in new })
    }

    private fun allowed(variable: ServerVariable): Set<String> = OrderedSet(variable.enumeration)

    private data class Entry(val server: Server?)
}
