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

package com.davils.kapi.runtime.server

/**
 * Makes a server that runs operations inside the process, for an application without Ktor.
 *
 * An application with Ktor installs [Kapi] instead, whose server answers over HTTP as well.
 *
 * @param configure configures the server as `install(Kapi)` does.
 * @return the server.
 * @throws com.davils.kore.core.validation.report.ValidationException if a setting is invalid.
 * @since 2.3.0
 */
public fun apiServer(configure: ServerSettingsBuilder.() -> Unit = {}): ApiServer {
    val builder = ServerSettingsBuilder()
    builder.configure()
    return ApiServer(builder.build())
}
