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

package com.davils.kapi.mcp.server

/**
 * Declares how a server introduces itself.
 * ```
 * val profile = serverProfile(name = "petstore", version = "1.4.0") {
 *     title = "Pet store"
 *     instructions = "Look a pet up before you change it."
 * }
 * ```
 *
 * @param name the name of the server, for programs.
 * @param version the version of the server.
 * @param block the rest.
 * @return the profile.
 * @throws com.davils.kore.core.validation.report.ValidationException if a value is out of its range.
 * @since 2.3.0
 */
public fun serverProfile(name: String, version: String, block: ServerProfileBuilder.() -> Unit = {}): ServerProfile {
    val builder = ServerProfileBuilder(name, version)
    builder.block()
    return builder.build()
}
