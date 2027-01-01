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
import com.davils.kapi.runtime.client.oauth.AuthorizationRequest
import com.davils.kapi.runtime.client.oauth.AuthorizationResponse
import com.davils.kapi.runtime.client.oauth.DeviceAuthorization
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.OAuthSettings
import com.davils.kapi.runtime.core.security.Secret
import io.ktor.http.URLBuilder
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val GRANT_TYPE: String = "grant_type"

private const val SCOPE: String = "scope"

private const val CLIENT_ID: String = "client_id"

private const val REFRESH_TOKEN: String = "refresh_token"

private const val CODE: String = "code"

private const val REDIRECT_URI: String = "redirect_uri"

private const val CODE_VERIFIER: String = "code_verifier"

private const val DEVICE_CODE: String = "device_code"

private const val PENDING: String = "authorization_pending"

private const val SLOW_DOWN: String = "slow_down"

private const val NO_ENDPOINT: String = "no endpoint"

private const val RESOURCE: String = "resource"

private const val NO_PKCE: String = "no code challenge"

private const val NOT_AUTHORIZED: String = "not authorized"

private const val EXPIRED: String = "expired"

internal const val NO_SUBJECT: String = "no subject token"

private const val NO_ASSERTION: String = "no assertion"

private const val OK: Int = 200

private const val MOST_DEVICE_SECONDS: Long = 24L * 60 * 60

private val defaultInterval: Duration = 5.seconds

private val slowDown: Duration = 5.seconds

private val shortestInterval: Duration = 1.milliseconds

private val longestInterval: Duration = 1.minutes

private val waitingErrors: Set<String> = setOf(PENDING, SLOW_DOWN)

private val longestSignIn: Duration = 15.minutes

internal class Grants(
    private val settings: OAuthSettings,
    private val endpoint: TokenEndpoint,
    private val discoverer: Discoverer,
    private val post: EndpointPost,
) {
    private val resource: List<Pair<String, String>> =
        listOfNotNull(settings.resource?.let { identifier -> RESOURCE to identifier })

    suspend fun obtain(asking: Asking): Answer {
        val url = discoverer.tokenUrl() ?: return Answer.Refused(NO_ENDPOINT, isPassing = true)
        return when (val grant = asking.grant) {
            Grant.ClientCredentials -> {
                endpoint.request(url, listOf(GRANT_TYPE to grant.name) + scopeOf(asking) + resource)
            }

            is Grant.RefreshToken -> {
                val fields = listOf(GRANT_TYPE to grant.name, REFRESH_TOKEN to grant.token.reveal())
                endpoint.request(url, fields + narrowed(asking) + resource)
            }

            is Grant.AuthorizationCode -> {
                val refused = Answer.Refused(NO_PKCE).takeUnless { isPkceUsable() }
                refused ?: authorized(url = url, grant = grant, asking = asking)
            }

            is Grant.DeviceCode -> {
                deviceAuthorized(url = url, grant = grant, asking = asking)
            }

            is Grant.TokenExchange -> {
                exchanged(url = url, grant = grant, asking = asking)
            }

            is Grant.JwtBearer -> {
                asserted(url = url, grant = grant, asking = asking)
            }
        }
    }

    private suspend fun isPkceUsable(): Boolean {
        if (!settings.isPkceRequired) return true
        return Pkce.METHOD in discoverer.metadata()?.codeChallengeMethods.orEmpty()
    }

    private fun scopeOf(asking: Asking): List<Pair<String, String>> =
        listOfNotNull((SCOPE to asking.scopes.joinToString(" ")).takeIf { asking.scopes.isNotEmpty() })

    private fun narrowed(asking: Asking): List<Pair<String, String>> {
        val asked = settings.scopes.takeIf { settings.grant is Grant.RefreshToken }.orEmpty()
        val names = asked.filter { name -> asking.granted == null || name in asking.granted }
        return listOfNotNull((SCOPE to names.joinToString(" ")).takeIf { names.isNotEmpty() })
    }

    private suspend fun authorized(url: String, grant: Grant.AuthorizationCode, asking: Asking): Answer {
        val pkce = Pkce.create(settings.crypto)
        val code = codeOf(grant = grant, pkce = pkce, asking = asking) ?: return Answer.Refused(NOT_AUTHORIZED)
        val fields = listOf(
            GRANT_TYPE to grant.name,
            CODE to code.reveal(),
            REDIRECT_URI to grant.redirectUri,
            CODE_VERIFIER to pkce.verifier,
        )
        return endpoint.request(url, fields + resource)
    }

    private suspend fun codeOf(grant: Grant.AuthorizationCode, pkce: Pkce, asking: Asking): Secret? {
        val authorization = discoverer.authorizationUrl() ?: return null
        val state = OAuthJson.random(settings.crypto)
        val fields = fieldsOf(grant = grant, pkce = pkce, state = state) + scopeOf(asking) + resource
        val target = withQuery(authorization, fields)
        val request = AuthorizationRequest(url = target, state = state, redirectUri = grant.redirectUri)
        val isIssuerReturned = settings.issuer.isNotEmpty() && discoverer.metadata()?.isIssuerReturned != false
        val response = asking.attendance.interactive(longestSignIn) { grant.redirect.authorize(request) }
        return response?.takeIf { found -> isAuthentic(found, state, isIssuerReturned) }?.code
    }

    private fun fieldsOf(grant: Grant.AuthorizationCode, pkce: Pkce, state: String): List<Pair<String, String>> =
        listOf(
            "response_type" to CODE,
            CLIENT_ID to settings.clientId,
            REDIRECT_URI to grant.redirectUri,
            "state" to state,
            "code_challenge" to pkce.challenge,
            "code_challenge_method" to Pkce.METHOD,
        )

    private fun withQuery(endpoint: String, fields: List<Pair<String, String>>): String {
        val builder = URLBuilder(endpoint)
        fields.forEach { [name, value] -> builder.parameters.append(name = name, value = value) }
        return builder.buildString()
    }

    private fun isAuthentic(response: AuthorizationResponse, state: String, isIssuerReturned: Boolean): Boolean {
        val isState = Secret(response.state) == Secret(state)
        val issuer = response.issuer
        val isIssuerMissing = issuer == null && !isIssuerReturned
        return isState && (isIssuerMissing || issuer == settings.issuer)
    }

    private suspend fun deviceAuthorized(url: String, grant: Grant.DeviceCode, asking: Asking): Answer {
        val [response, authorization] = shownOf(grant, asking) ?: return Answer.Refused(NOT_AUTHORIZED)
        return polled(
            url = url,
            grant = grant,
            response = response,
            authorization = authorization,
            attendance = asking.attendance,
        )
    }

    private suspend fun shownOf(grant: Grant.DeviceCode, asking: Asking): Pair<DeviceResponse, DeviceAuthorization>? {
        val fields = scopeOf(asking) + resource
        val posted = discoverer.deviceUrl()?.let { found -> post.post(url = found, fields = fields, isProven = false) }
        val reply = (posted as? Reply.Answered)?.takeIf { found -> found.status == OK }
        val response = reply?.let { found -> DeviceResponse.of(found.content) }
        val authorization = response?.let(::authorizationOf) ?: return null
        return asking.attendance.interactive(longestSignIn) {
            grant.prompt.show(authorization)
            response to authorization
        }
    }

    private fun authorizationOf(response: DeviceResponse): DeviceAuthorization? {
        val complete = response.verificationUriComplete?.takeIf(Texts::isProtectedPage)
        val expiresIn = OAuthJson.seconds(value = response.expiresIn, most = MOST_DEVICE_SECONDS)?.seconds
        val isUsable = Texts.isProtectedPage(response.verificationUri) && response.deviceCode.isNotEmpty()
        val lifetime = expiresIn?.takeIf { isUsable } ?: return null
        return DeviceAuthorization(
            userCode = response.userCode,
            verificationUri = response.verificationUri,
            verificationUriComplete = complete,
            expiresIn = lifetime,
        )
    }

    private suspend fun polled(
        url: String,
        grant: Grant.DeviceCode,
        response: DeviceResponse,
        authorization: DeviceAuthorization,
        attendance: Attendance,
    ): Answer {
        val deadline = settings.timeSource.markNow() + minOf(a = authorization.expiresIn, b = grant.maxWait)
        val asked = OAuthJson.seconds(value = response.interval, most = MOST_DEVICE_SECONDS)?.seconds ?: defaultInterval
        var interval = maxOf(a = asked, b = grant.minimumInterval)
        var answer: Answer = Answer.Refused(EXPIRED)
        var isPolling = true
        val fields = listOf(GRANT_TYPE to grant.name, DEVICE_CODE to response.deviceCode) + resource
        while (isPolling && deadline.hasNotPassedNow()) {
            val isAttended = attendance.interactive(Duration.INFINITE) {
                delay(minOf(a = interval, b = -deadline.elapsedNow()))
                true
            }
            val polled = endpoint.request(url, fields).takeIf { isAttended == true } ?: answer
            val refused = polled as? Answer.Refused
            if (refused?.error == SLOW_DOWN) interval += slowDown
            if (refused?.isPassing == true) interval = longer(interval)
            isPolling = refused?.isPassing == true || refused?.error in waitingErrors
            answer = polled.takeUnless { isPolling } ?: answer
        }
        return answer
    }

    private fun longer(interval: Duration): Duration {
        val doubled = (interval * 2).coerceAtLeast(shortestInterval)
        return doubled.coerceAtMost(maxOf(a = interval, b = longestInterval))
    }

    private suspend fun asserted(url: String, grant: Grant.JwtBearer, asking: Asking): Answer {
        val first = Assertions.of(grant) ?: return Answer.Refused(NO_ASSERTION)
        val answer = presented(url = url, grant = grant, assertion = first, asking = asking)
        val second = Assertions.after(grant = grant, assertion = first, answer = answer)
        return second?.let { found -> presented(url = url, grant = grant, assertion = found, asking = asking) }
            ?: answer
    }

    private suspend fun presented(url: String, grant: Grant.JwtBearer, assertion: Secret, asking: Asking): Answer {
        val fields = listOf(GRANT_TYPE to grant.name, "assertion" to assertion.reveal())
        return endpoint.request(url, fields + scopeOf(asking) + resource)
    }

    private suspend fun exchanged(url: String, grant: Grant.TokenExchange, asking: Asking): Answer {
        val pair = asking.pair ?: return Answer.Refused(NO_SUBJECT)
        val token = pair.subject
        val actor = pair.actor
        val optional = listOf(
            "actor_token" to actor?.reveal(),
            "actor_token_type" to grant.actorTokenType?.takeIf { actor != null },
            "audience" to grant.audience,
            RESOURCE to (grant.resource ?: settings.resource),
            "requested_token_type" to grant.requestedTokenType,
        )
        val present = optional.mapNotNull { [name, value] -> value?.let { found -> name to found } }
        val fields = buildList {
            add(GRANT_TYPE to grant.name)
            add("subject_token" to token.reveal())
            add("subject_token_type" to grant.subjectTokenType)
            addAll(present)
            addAll(scopeOf(asking))
        }
        return endpoint.request(url, fields)
    }
}
