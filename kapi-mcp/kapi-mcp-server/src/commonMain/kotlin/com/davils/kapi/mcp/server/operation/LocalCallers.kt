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

package com.davils.kapi.mcp.server.operation

import com.davils.kapi.mcp.operation.OperationCaller
import com.davils.kapi.mcp.server.internal.LocalCaller
import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.operation.Routes

/**
 * Runs the operations behind tools inside the server that serves them, without a request over the network.
 * ```
 * val server = install(Kapi) { authorizer("mcp", tokens) }
 * val local = localCaller(server, petRoutes(service)) { scheme("petstoreAuth", via = "mcp") }
 * catalog.add(contribution("pets") { operations(petTools, local) })
 * ```
 * Every check of the operation applies as over HTTP: admission, limits, the scopes of the caller, the reading of the
 * input and telemetry. The limits are shared with the route that serves the same operations.
 *
 * @param server the server whose settings apply.
 * @param routes the operations.
 * @param block the settings.
 * @return what carries out the operations.
 * @throws com.davils.kore.core.validation.report.ValidationException if a setting is out of its range.
 * @since 2.3.0
 */
public fun localCaller(
    server: ApiServer,
    routes: Routes,
    block: LocalCallerSettingsBuilder.() -> Unit = {},
): OperationCaller {
    val builder = LocalCallerSettingsBuilder()
    builder.block()
    return LocalCaller(server, routes, builder.build())
}
