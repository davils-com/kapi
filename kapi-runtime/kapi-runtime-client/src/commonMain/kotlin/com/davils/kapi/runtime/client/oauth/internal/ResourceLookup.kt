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

import com.davils.kapi.runtime.client.internal.Texts
import com.davils.kapi.runtime.client.oauth.DiscoveryFailure
import com.davils.kapi.runtime.client.oauth.ResourceMetadata
import com.davils.kore.core.outcome.Outcome
import io.ktor.http.Url
import io.ktor.http.parseUrl
import kotlinx.serialization.json.JsonObject

private const val MOST_SERVERS: Int = 16

internal class ResourceLookup(private val documents: Documents) {
    suspend fun of(url: String, published: String?): Outcome<ResourceMetadata, DiscoveryFailure> {
        val places = published?.let(::listOf) ?: WellKnown.resourcePlaces(url)
        return documents.firstOf(places) { text -> read(text, url) }
    }

    private fun read(text: String, url: String): Outcome<ResourceMetadata, DiscoveryFailure> {
        val json = OAuthJson.objectOf(text)
        val metadata = json?.let(::metadataOf) ?: return Outcome.Failure(DiscoveryFailure.Malformed)
        val found: Outcome<ResourceMetadata, DiscoveryFailure> = Outcome.Success(metadata)
        return found.takeIf { covers(metadata.resource, url) } ?: Outcome.Failure(DiscoveryFailure.Mismatched)
    }

    private fun metadataOf(json: JsonObject): ResourceMetadata? {
        val resource = OAuthJson.text(json, "resource") ?: return null
        val servers = OAuthJson.texts(json, "authorization_servers").filter(Texts::isProtectedUrl)
        return ResourceMetadata(
            resource = resource,
            authorizationServers = servers.take(MOST_SERVERS),
            scopes = OAuthJson.texts(json, "scopes_supported").toSet(),
            name = OAuthJson.text(json, "resource_name"),
            documentation = OAuthJson.text(json, "resource_documentation"),
            isDpopRequired = OAuthJson.isTrue(json, "dpop_bound_access_tokens_required"),
        )
    }

    private fun covers(resource: String, url: String): Boolean {
        val named = parseUrl(resource)?.takeIf { '#' !in resource }
        val asked = parseUrl(url)
        if (named == null || asked == null) return false
        val path = pathOf(named)
        val isAbove = pathOf(asked) == path || pathOf(asked).startsWith("$path/")
        val isSameQuery = named.encodedQuery.isEmpty() || named.encodedQuery == asked.encodedQuery
        return originOf(named) == originOf(asked) && isAbove && isSameQuery
    }

    private fun pathOf(url: Url): String = url.encodedPath.trimEnd('/')

    private fun originOf(url: Url): Triple<String, String, Int> =
        Triple(first = url.protocol.name, second = url.host.lowercase(), third = url.port)
}
