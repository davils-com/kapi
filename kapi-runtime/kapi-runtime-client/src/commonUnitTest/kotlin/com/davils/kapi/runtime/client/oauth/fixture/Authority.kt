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

package com.davils.kapi.runtime.client.oauth.fixture

import com.davils.kapi.runtime.client.oauth.AuthorizationDiscovery
import com.davils.kapi.runtime.client.oauth.AuthorizationDiscoveryBuilder
import com.davils.kapi.runtime.client.oauth.authorizationDiscovery
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode

internal class Authority(
    documents: Map<String, String>,
    private val configure: AuthorizationDiscoveryBuilder.() -> Unit = {},
    created: HttpStatusCode = HttpStatusCode.Created,
) {
    private val asked: MutableList<String> = mutableListOf()

    private val sent: MutableList<String> = mutableListOf()

    private val engine: MockEngine = MockEngine { request ->
        val url = request.url.toString()
        val content = request.body.toByteArray().decodeToString()
        asked += url
        sent += content
        val found = HttpStatusCode.OK.takeIf { content.isEmpty() } ?: created
        val document = documents[url]
        json(content = document.orEmpty(), status = found.takeIf { document != null } ?: HttpStatusCode.NotFound)
    }

    val urls: List<String> get() = asked.toList()

    val bodies: List<String> get() = sent.toList()

    suspend fun <T> ask(block: suspend (AuthorizationDiscovery) -> T): T =
        HttpClient(engine) { followRedirects = false }.use { http -> block(authorizationDiscovery(http, configure)) }
}
