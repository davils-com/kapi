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

package com.davils.kapi.mcp.server.fixture

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.endpoint.EndpointSettingsBuilder
import com.davils.kapi.mcp.server.endpoint.endpoint
import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.mount
import com.davils.kapi.runtime.server.operation.Routes
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.runTestApplication
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val LONGEST: Duration = 20.seconds

internal suspend fun serve(
    catalog: Catalog = catalogOf(),
    settings: EndpointSettingsBuilder.() -> Unit = {},
    server: ServerSettingsBuilder.() -> Unit = {},
    profile: ServerProfile = com.davils.kapi.mcp.server.fixture.profile,
    block: suspend (Visitor) -> Unit,
) {
    val served = endpoint(catalog, profile, settings)
    mounted(served, server, block)
    served.close()
}

internal suspend fun mounted(
    routes: Routes,
    server: ServerSettingsBuilder.() -> Unit = {},
    block: suspend (Visitor) -> Unit,
) {
    withTimeout(LONGEST) {
        runTestApplication {
            application {
                install(Kapi, server)
                routing { mount(routes) }
            }
            block(Visitor(client))
        }
    }
}
