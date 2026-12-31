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

package com.davils.kapi.mcp.server.line

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.server.ServerProfile

/**
 * Makes a server that offers [catalog] over standard input and output, for clients that start their servers
 * themselves.
 * ```
 * lineServer(catalog, profile).serve(System.`in`.asSource().buffered(), System.out.asSink().buffered())
 * ```
 *
 * @param catalog what is offered.
 * @param profile how the server introduces itself.
 * @param block the settings.
 * @return the server.
 * @throws com.davils.kore.core.validation.report.ValidationException if a setting is out of its range.
 * @since 2.3.0
 */
public fun lineServer(
    catalog: Catalog,
    profile: ServerProfile,
    block: LineServerSettingsBuilder.() -> Unit = {},
): LineServer {
    val builder = LineServerSettingsBuilder()
    builder.block()
    return LineServer(catalog, profile, builder.build())
}
