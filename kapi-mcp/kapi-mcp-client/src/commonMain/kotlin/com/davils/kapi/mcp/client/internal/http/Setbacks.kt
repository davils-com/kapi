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

package com.davils.kapi.mcp.client.internal.http

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.internal.Challenge
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.oauth.AuthenticationChallenge

private const val UNAUTHORIZED: Int = 401

private const val FORBIDDEN: Int = 403

private const val NOT_FOUND: Int = 404

private const val INSUFFICIENT: String = "insufficient_scope"

private const val SESSION: String = "The server does not know the session any more"

internal object Setbacks {
    private val success: Set<Int> = (200..299).toSet()

    private val passing: Set<Int> = setOf(425, 429, 502, 503, 504)

    private val schemes: List<String> = listOf("Bearer", "DPoP")

    fun isSuccess(status: Int): Boolean = status in success

    fun isPassing(status: Int): Boolean = status in passing

    fun of(failure: CallFailure): Setback {
        val isMalformed = failure is CallFailure.TooLarge ||
            failure is CallFailure.Framing ||
            failure is CallFailure.Encoding
        val isPassing = failure is CallFailure.Unreachable ||
            failure is CallFailure.Rejected ||
            failure == CallFailure.TimedOut
        val reason = failure.toString()
        return Setback(RemoteFailure.Malformed(reason)).takeIf { isMalformed }
            ?: Setback(RemoteFailure.Unreachable(reason), isPassing)
    }

    fun of(answered: Exchange.Answered, hasSession: Boolean): Setback {
        val status = answered.status
        val isLost = status == NOT_FOUND && hasSession
        return refusalOrNull(answered)
            ?: Setback(RemoteFailure.Unreachable(SESSION), isSessionLost = true).takeIf { isLost }
            ?: Setback(RemoteFailure.Rejected(status), isPassing = isPassing(status))
    }

    fun isSettled(status: Int, hasSession: Boolean): Boolean =
        status == UNAUTHORIZED || status == FORBIDDEN || (status == NOT_FOUND && hasSession)

    private fun refusalOrNull(answered: Exchange.Answered): Setback? {
        val challenges = AuthenticationChallenge.of(answered.headers)
        val found = challenges.firstOrNull { challenge -> schemes.any(challenge::isOf) }
        val scopes = found?.scopes.orEmpty()
        val isWidening = found?.error == INSUFFICIENT
        val asked = Challenge(scopes, found?.resourceMetadata, isWidening)
        val login = Setback(RemoteFailure.LoginRequired(scopes), challenge = asked)
        val refusal = Setback(RemoteFailure.Forbidden(scopes), challenge = asked.takeIf { isWidening })
        return login.takeIf { answered.status == UNAUTHORIZED } ?: refusal.takeIf { answered.status == FORBIDDEN }
    }
}
