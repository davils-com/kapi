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

import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.OAuthSettings
import com.davils.kapi.runtime.client.oauth.TokenTypes
import com.davils.kapi.runtime.core.security.Secret
import kotlin.time.Duration.Companion.seconds

private const val OK: Int = 200

private const val BAD_REQUEST: Int = 400

private const val FIRST_SERVER_ERROR: Int = 500

private val passingStatuses: Set<Int> = setOf(408, 429)

private val passingErrors: Set<String> = setOf("server_error", "temporarily_unavailable")

private val finalErrors: Set<String> =
    setOf("invalid_grant", "invalid_scope", "invalid_request", "unauthorized_client", "unsupported_grant_type")

private const val BEARER: String = "bearer"

private const val DPOP: String = "dpop"

private const val NO_ACCESS: String = "n_a"

private const val MALFORMED: String = "malformed answer"

private const val MOST_LIFETIME: Long = 10L * 365 * 24 * 60 * 60

internal class TokenEndpoint(private val post: EndpointPost, private val settings: OAuthSettings) {
    suspend fun request(url: String, fields: List<Pair<String, String>>): Answer =
        when (val reply = post.post(url = url, fields = fields, isProven = true)) {
            is Reply.Failed -> Answer.Refused(reply.reason, isPassing = reply.isPassing)
            is Reply.Answered -> answerOf(reply)
        }

    fun held(response: TokenResponse): HeldToken? {
        val isUsable = isExpected(response) && response.accessToken.isNotEmpty()
        val lifetime = OAuthJson.seconds(value = response.expiresIn, most = MOST_LIFETIME)?.seconds
        val now = settings.timeSource.markNow()
        val renewal = lifetime?.let { found -> now + (found - minOf(a = settings.leeway, b = found / 2)) }
        val token = HeldToken(
            access = Secret(response.accessToken),
            renewal = renewal,
            expires = lifetime?.let { found -> now + found },
        )
        return token.takeIf { isUsable }
    }

    private fun isExpected(response: TokenResponse): Boolean {
        val expected = DPOP.takeIf { settings.dpop != null } ?: BEARER
        if (response.tokenType.equals(expected, ignoreCase = true)) return true
        return response.tokenType.equals(NO_ACCESS, ignoreCase = true) && isAskedFor(response.issuedTokenType)
    }

    private fun isAskedFor(issued: String?): Boolean {
        val asked = (settings.grant as? Grant.TokenExchange)?.requestedTokenType
        return issued != null && issued == asked && issued != TokenTypes.ACCESS_TOKEN
    }

    private fun answerOf(reply: Reply.Answered): Answer {
        if (reply.status != OK) return refusedOf(reply)
        val response = TokenResponse.of(reply.content)
        return response?.let(Answer::Given) ?: Answer.Refused(MALFORMED)
    }

    private fun refusedOf(reply: Reply.Answered): Answer {
        val error = OAuthJson.errorOf(reply.content)
        val isOverloaded = reply.status >= FIRST_SERVER_ERROR || reply.status in passingStatuses
        val isNamed = error != null && error !in passingErrors
        return Answer.Refused(
            reason = "status ${reply.status}",
            error = error,
            isPassing = error in passingErrors || (isOverloaded && !isNamed),
            isFinal = error in finalErrors || (reply.status == BAD_REQUEST && error == null),
        )
    }
}
