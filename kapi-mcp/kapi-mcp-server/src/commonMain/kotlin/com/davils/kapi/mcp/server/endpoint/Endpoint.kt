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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.internal.EndpointOperations
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kore.core.annotation.DavilsInternal

/**
 * Offers a catalog to the clients of the Model Context Protocol over HTTP, for `mount` like any other [Routes]. Made
 * with [endpoint].
 *
 * It must be mounted at the root of the server, because clients look for the metadata of a protected resource there.
 * It speaks the version 2026-07-28, which needs no session, and as [EndpointSettings.handshakes] says the versions
 * before it.
 *
 * Every request passes the checks of the server first: size, rate, places and credentials. A call then runs as the
 * principal of its caller. Without a session a client that leaves cancels its call; in a session the call goes on, and
 * the client can come back for the answer. Thread-safe.
 *
 * @property settings the settings of the endpoint.
 * @since 2.3.0
 */
public class Endpoint internal constructor(
    catalog: Catalog,
    profile: ServerProfile,
    public val settings: EndpointSettings,
) : Routes {
    private val served: EndpointOperations = EndpointOperations(catalog, profile, settings)

    /**
     * The operations of the endpoint: one for the messages, one for the streams of the server, one for the end of a
     * session and, for a protected resource, one for its metadata.
     *
     * @since 2.3.0
     */
    override val operations: List<Operation> = served.all

    /**
     * Ends every session and cancels what runs in it, and ends the answers to clients that listen for changes. Clients
     * learn that their session is gone with their next request. The endpoint still serves requests afterwards, but lets
     * nobody listen anymore, so a server stops taking them first.
     *
     * @since 2.3.0
     */
    public suspend fun close() {
        served.close()
    }

    /**
     * Shows the settings.
     *
     * @return the endpoint as text.
     * @since 2.3.0
     */
    override fun toString(): String = "Endpoint($settings)"
}
