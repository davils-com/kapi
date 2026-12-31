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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.login.SavedLogin
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.OAuthTokens
import com.davils.kapi.runtime.core.security.Secret

internal class LoginSession(val tokens: OAuthTokens, val origin: SavedLogin) {
    val isQuiet: Boolean
        get() {
            val grant = tokens.grant.value
            return grant !is Grant.AuthorizationCode && grant !is Grant.DeviceCode
        }

    val refreshToken: Secret? get() = (tokens.grant.value as? Grant.RefreshToken)?.token

    suspend fun token(): Secret? = when (isQuiet) {
        true -> tokens.token()
        false -> tokens.heldToken()
    }
}
