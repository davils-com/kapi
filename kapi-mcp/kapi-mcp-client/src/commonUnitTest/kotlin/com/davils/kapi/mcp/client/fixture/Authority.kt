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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.client.login.LoginStore
import com.davils.kapi.mcp.client.login.SavedLogin
import com.davils.kapi.runtime.client.oauth.AuthorizationResponse
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.core.security.Secret

internal const val ISSUER: String = "https://login.example.com"

internal const val METADATA: String = "https://mcp.example.com/.well-known/oauth-protected-resource/mcp"

internal const val SERVER_METADATA: String = "$ISSUER/.well-known/oauth-authorization-server"

internal const val TOKENS: String = "$ISSUER/token"

internal const val REGISTRATION: String = "$ISSUER/register"

internal const val REVOCATION: String = "$ISSUER/revoke"

internal const val AUTHORIZATION: String = "Authorization"

internal const val READ_SCOPE: String = "notes:read"

internal class Authority(
    private val more: String = "",
    private val isLasting: Boolean = true,
    private val scopes: String = """"$READ_SCOPE","offline_access"""",
) : LoginStore {
    val visits: MutableList<Map<String, String>> = mutableListOf()

    val accepted: MutableSet<String> = mutableSetOf()

    val saved: MutableMap<String, SavedLogin> = mutableMapOf()

    private var issued: Int = 0

    val grant: Grant = Grant.AuthorizationCode("app:/cb") { request ->
        visits += Forms.fields(request.url.substringAfter('?'))
        AuthorizationResponse(code = Secret("c"), state = request.state)
    }

    override suspend fun load(server: String): SavedLogin? = saved[server]

    override suspend fun save(server: String, login: SavedLogin) {
        saved[server] = login
    }

    override suspend fun forget(server: String) {
        saved.remove(server)
    }

    fun guard(routes: Routes) {
        routes.before { asked -> challenge().takeIf { asked.url == ADDRESS && !isKnown(asked) } }
        routes.on(METADATA) { Served(body = """{"resource":"$ADDRESS","authorization_servers":["$ISSUER"]}""") }
        routes.on(SERVER_METADATA) { Served(body = metadata()) }
        routes.on(REGISTRATION) { Served(status = 201, body = """{"client_id":"c-1"}""") }
        routes.on(REVOCATION) { Served() }
        routes.on(TOKENS) { Served(body = token()) }
    }

    fun challenge(status: Int = 401, error: String = "invalid_token", scope: String = READ_SCOPE): Served {
        val field = """Bearer error="$error", scope="$scope", resource_metadata="$METADATA""""
        return Served(status = status, headers = mapOf("WWW-Authenticate" to field))
    }

    private fun isKnown(asked: Asked): Boolean = asked.header(AUTHORIZATION)?.removePrefix("Bearer ") in accepted

    private fun token(): String {
        issued += 1
        accepted += "t$issued"
        val refresh = ""","refresh_token":"r$issued"""".takeIf { isLasting }.orEmpty()
        return """{"access_token":"t$issued","token_type":"Bearer","expires_in":300$refresh}"""
    }

    private fun metadata(): String =
        """{"issuer":"$ISSUER","authorization_endpoint":"$ISSUER/authorize","token_endpoint":"$TOKENS",""" +
            """"registration_endpoint":"$REGISTRATION","revocation_endpoint":"$REVOCATION",""" +
            """"response_types_supported":["code"],"code_challenge_methods_supported":["S256"],""" +
            """"scopes_supported":[$scopes]$more}"""
}
