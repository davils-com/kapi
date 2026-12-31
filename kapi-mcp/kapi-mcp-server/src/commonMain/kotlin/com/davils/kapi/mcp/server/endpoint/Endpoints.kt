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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.server.ServerProfile

/**
 * Makes an endpoint that offers [catalog] over HTTP.
 * ```
 * val endpoint = endpoint(catalog, profile) {
 *     security(SchemeUse("mcp", CredentialSource.Bearer, setOf("pets:read")))
 *     resource("https://api.example.com/mcp") {
 *         authorizationServer("https://login.example.com")
 *         scopes("pets:read", "pets:write")
 *     }
 * }
 * routing { mount(endpoint) }
 * ```
 * Without `security` the endpoint is open to every program on the machine and refuses requests under any other name
 * than that of the machine.
 *
 * @param catalog what is offered.
 * @param profile how the server introduces itself.
 * @param block the settings.
 * @return the endpoint.
 * @throws com.davils.kore.core.validation.report.ValidationException if a setting is out of its range.
 * @since 2.3.0
 */
public fun endpoint(
    catalog: Catalog,
    profile: ServerProfile,
    block: EndpointSettingsBuilder.() -> Unit = {},
): Endpoint {
    val builder = EndpointSettingsBuilder()
    builder.block()
    return Endpoint(catalog, profile, builder.build())
}
