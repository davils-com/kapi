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

package com.davils.kapi.mcp.server.fixture

import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.security.Authorization
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kapi.runtime.server.security.PresentedCredential
import com.davils.kore.core.principal.principal
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header

internal const val TOKENS: String = "tokens"

internal const val ADA: String = "ada"

internal const val BOB: String = "bob"

internal const val USE: String = "mcp:use"

private val granted: Map<String, Set<String>> = mapOf(
    ADA to setOf(USE, "pets:read", "pets:write"),
    BOB to setOf(USE, "pets:read"),
    "guest" to emptySet(),
)

internal val tokens: Authorizer = Authorizer { attempt ->
    val name = (attempt.credential as PresentedCredential.Token).token.reveal()
    val scopes = granted[name]
    when (scopes?.containsAll(attempt.scopes)) {
        null -> Authorization.InvalidToken
        true -> Authorization.Granted(principal(name))
        false -> Authorization.Forbidden(attempt.scopes)
    }
}

internal fun bearer(vararg scopes: String): SchemeUse =
    SchemeUse(scheme = TOKENS, source = CredentialSource.Bearer, scopes = scopes.toSet())

internal fun HttpRequestBuilder.by(name: String) {
    header(key = "Authorization", value = "Bearer $name")
}
