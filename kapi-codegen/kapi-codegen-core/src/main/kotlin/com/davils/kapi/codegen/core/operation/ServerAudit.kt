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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.openapi.model.server.Server

private const val ROOT: String = "/"

internal class ServerAudit(private val scope: PlanScope) {
    private val shared: Set<Address> = addressesOf(scope.document.servers).ifEmpty { setOf(Address(ROOT)) }

    fun audit(site: OperationSite) {
        val declared = site.operation.servers.ifEmpty { site.item.servers }
        val addresses = addressesOf(declared)
        val other = (addresses - shared).firstOrNull() ?: return
        scope.findings.warn(
            CodegenCodes.OPERATION_SERVER,
            "The generated client calls the operation ${site.name} at its one address as every other, not at the " +
                "server ${shown(other.url)} the document gives it; generate it from a document of its own to call it " +
                "there",
            site.operation.location,
        )
    }

    private fun addressesOf(servers: List<Server>): Set<Address> = servers.map(::addressOf).toSet()

    private fun addressOf(server: Server): Address = Address(
        url = server.url.removeSuffix(ROOT).ifEmpty { ROOT },
        defaults = server.variables.mapValues { [_, variable] -> variable.default },
    )

    private data class Address(val url: String, val defaults: Map<String, String?> = emptyMap())
}
