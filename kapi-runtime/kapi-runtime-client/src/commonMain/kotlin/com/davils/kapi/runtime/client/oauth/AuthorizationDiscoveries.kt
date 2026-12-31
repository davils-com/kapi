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

package com.davils.kapi.runtime.client.oauth

import io.ktor.client.HttpClient

/**
 * Creates an [AuthorizationDiscovery].
 *
 * @param http what it asks with, created with `followRedirects = false`; it stays open.
 * @param configure configures the discovery.
 * @return the discovery.
 * @throws com.davils.kore.core.validation.report.ValidationException if the configuration is not valid.
 * @since 2.3.0
 */
public fun authorizationDiscovery(
    http: HttpClient,
    configure: AuthorizationDiscoveryBuilder.() -> Unit = {},
): AuthorizationDiscovery {
    val builder = AuthorizationDiscoveryBuilder(http)
    builder.configure()
    return builder.build()
}
