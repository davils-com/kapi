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

import com.davils.kapi.runtime.client.oauth.Revocation
import com.davils.kapi.runtime.core.security.Secret

private const val OK: Int = 200

private const val REFRESH: String = "refresh_token"

private const val ACCESS: String = "access_token"

internal class Revoker(private val discoverer: Discoverer, private val post: EndpointPost) {
    suspend fun revoke(refresh: Secret?, access: Secret?): Revocation {
        val token = refresh ?: access ?: return Revocation.NothingHeld
        val hint = REFRESH.takeIf { refresh != null } ?: ACCESS
        return revoked(listOf("token" to token.reveal(), "token_type_hint" to hint))
    }

    private suspend fun revoked(fields: List<Pair<String, String>>): Revocation {
        val url = discoverer.revocationUrl() ?: return Revocation.Unsupported
        val reply = post.post(url = url, fields = fields, isProven = false)
        val isRevoked = (reply as? Reply.Answered)?.status == OK
        return Revocation.Revoked.takeIf { isRevoked } ?: Revocation.Failed
    }
}
