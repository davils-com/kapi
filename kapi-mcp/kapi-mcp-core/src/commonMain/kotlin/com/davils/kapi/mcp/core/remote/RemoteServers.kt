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

package com.davils.kapi.mcp.core.remote

import com.davils.kore.core.validation.report.ValidationException

/**
 * Describes a server elsewhere outside a contribution, to connect to it or to add it to several contributions.
 *
 * @param name the name of the server, unique within a contribution.
 * @param block declares the server.
 * @return the server.
 * @throws ValidationException if the server is not valid.
 * @since 2.3.0
 */
public fun remoteServer(name: String, block: RemoteServerBuilder.() -> Unit): RemoteServer {
    val builder = RemoteServerBuilder(name)
    builder.block()
    return builder.build()
}
