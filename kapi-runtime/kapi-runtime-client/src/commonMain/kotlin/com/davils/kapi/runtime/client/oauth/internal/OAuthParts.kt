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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.kapi.runtime.client.oauth.OAuthEvent
import com.davils.kapi.runtime.client.oauth.OAuthSettings
import com.davils.konfetti.core.publish.Emitter
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope

internal class OAuthParts(http: HttpClient, val settings: OAuthSettings) {
    val scope: CoroutineScope = http

    val events: Emitter<OAuthEvent> = Emitter(settings.events, OAuthEvent.TOPIC)

    private val transport: OAuthHttp =
        OAuthHttp(http = http, destinations = settings.destinations, timeout = settings.timeout)

    val discoverer: Discoverer = Discoverer(ServerLookup(Documents(transport)), settings, scope)

    private val post: EndpointPost = EndpointPost(transport, settings)

    val endpoint: TokenEndpoint = TokenEndpoint(post, settings)

    val grants: Grants = Grants(settings = settings, endpoint = endpoint, discoverer = discoverer, post = post)

    val revoker: Revoker = Revoker(discoverer, post)
}
