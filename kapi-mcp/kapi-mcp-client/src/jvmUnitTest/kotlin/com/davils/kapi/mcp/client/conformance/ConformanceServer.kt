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

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.core.catalog.CatalogNaming
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.mcp.server.endpoint.endpoint
import com.davils.kapi.mcp.server.serverProfile
import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.mount
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kore.core.outcome.Outcome
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import kotlin.time.Duration.Companion.milliseconds

private const val MACHINE: String = "127.0.0.1"

internal object ConformanceServer {
    suspend fun serving(block: suspend (address: String) -> Unit) {
        val served = offered()
        val host = embeddedServer(CIO, port = 0, host = MACHINE) {
            install(Kapi)
            routing { mount(served) }
        }
        val running = host.startSuspend()
        val connectors = running.engine.resolvedConnectors()
        block("http://$MACHINE:${connectors.first().port}/mcp")
        running.stopSuspend()
    }

    private fun offered(): Routes {
        val catalog = catalog(jsonSchemas()) { naming = CatalogNaming.PLAIN }
        val added = catalog.add(everything())
        check(added == Outcome.Success(Unit)) { added.toString() }
        val changes = Changes(catalog)
        changes.offer()
        val profile = serverProfile(name = "kapi-conformance", version = "1") {
            logging()
            tasks {
                after = 250.milliseconds
                pollInterval = 50.milliseconds
            }
        }
        return endpoint(catalog, profile)
    }
}
