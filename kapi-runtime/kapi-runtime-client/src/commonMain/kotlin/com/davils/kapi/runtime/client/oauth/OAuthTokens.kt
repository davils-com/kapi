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

package com.davils.kapi.runtime.client.oauth

import com.davils.kapi.runtime.client.internal.Texts
import com.davils.kapi.runtime.client.oauth.internal.ExchangePair
import com.davils.kapi.runtime.client.oauth.internal.NO_SUBJECT
import com.davils.kapi.runtime.client.oauth.internal.OAuthParts
import com.davils.kapi.runtime.client.oauth.internal.TokenHolder
import com.davils.kapi.runtime.client.oauth.internal.TokenHolders
import com.davils.kapi.runtime.core.security.RefreshingTokenSource
import com.davils.kapi.runtime.core.security.Secret
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.StateFlow

/**
 * An OAuth 2 token source of RFC 6749 that a client hands to its credentials: it gets an access token by its grant,
 * keeps it until shortly before it expires, replaces it when the server rejects it and revokes it on request.
 *
 * Every endpoint is `https` (`http` only on this machine) and passes the destination policy; every answer is read up
 * to 64 KiB and only a `bearer` token, or a `DPoP` token when the source binds tokens to a DPoP key, is accepted.
 * Tokens are held as [Secret] and never shown; events name the grant and the reason a token was refused, never a
 * token. The metadata of the issuer, when there is one, are discovered once and kept.
 *
 * Concurrent callers wait for one request and share its result, a failure too; the source is safe to share between
 * coroutines and threads. The request runs in the scope of the `HttpClient` with the context of the caller that began
 * it, so a caller that gives up ends only its own wait and a rotated refresh token is never lost. After two failures in
 * a row that may pass, such as a server out of reach or a status of 500, the source hands out no token for a pause of
 * two to ten seconds instead of asking again.
 *
 * An interactive grant, the authorization code with PKCE or the device authorization, waits for the user. It goes on
 * when the time limit of its callers expires, so a later call finds the token, and ends once every caller was
 * cancelled, or after 15 minutes. A token exchange asks its subject and its actor before every use, in the coroutine of
 * the caller, and holds the tokens of every pair apart, of the last [OAuthSettings.maxSubjects] pairs, so one source
 * serves many users.
 *
 * @since 1.0.0
 */
public class OAuthTokens internal constructor(
    http: HttpClient,
    /**
     * The settings of the source.
     *
     * @since 1.0.0
     */
    public val settings: OAuthSettings,
) : RefreshingTokenSource {
    private val parts: OAuthParts = OAuthParts(http, settings)

    private val holder: TokenHolder = TokenHolder(parts)

    private val holders: TokenHolders = TokenHolders(parts)

    /**
     * The grant the source asks with next: the configured one until the server hands out a refresh token, then the
     * refresh token grant with the latest refresh token, until the server refuses that one for good. A token exchange
     * stays the configured one, since every subject has a refresh token of its own.
     *
     * @since 1.0.0
     */
    public val grant: StateFlow<Grant> = holder.grant

    override suspend fun token(): Secret? = seat(isReported = true)?.run { holder.token(pair) }

    override suspend fun refresh(rejected: Secret?): Boolean =
        seat(isReported = true)?.run { holder.refresh(rejected, pair) } == true

    /**
     * Returns the token the source holds, without asking the server or a person for a new one. With a token exchange it
     * is the token of the subject and the actor the caller has now.
     *
     * @return the token, or `null` without one or if it expires within [OAuthSettings.leeway].
     * @since 2.3.0
     */
    public suspend fun heldToken(): Secret? = seat(isReported = false)?.run { holder.held() }

    /**
     * Gets a token with further scopes, for a call that was refused with `insufficient_scope`. It asks for every scope
     * asked for so far and for [scopes], so a person may have to sign in again. Without a new token the one held so
     * far stays.
     *
     * @param scopes the scopes, as [AuthenticationChallenge.scopes] names them.
     * @return whether there is a new token; `false` for something that is no scope and for a
     * [Grant.RefreshToken], which never grants more than it did.
     * @since 2.3.0
     */
    public suspend fun widen(scopes: Set<String>): Boolean {
        val isWidening = scopes.all(Texts::isScope) && settings.grant !is Grant.RefreshToken
        val seat = seat(isReported = true).takeIf { isWidening }
        return seat?.run { holder.widen(scopes, pair) } == true
    }

    /**
     * Returns the scopes the server granted with the token the source holds, which may be fewer than
     * [OAuthSettings.scopes]. With a token exchange it is the token of the subject and the actor the caller has now.
     * It asks the server for nothing.
     *
     * @return the scopes the server named; those the source asked for when it named none; empty without a token.
     * @since 2.1.0
     */
    public suspend fun grantedScopes(): Set<String> {
        val seat = seat(isReported = false)
        return seat?.run { holder.scopes() }.orEmpty()
    }

    /**
     * Returns the metadata of the issuer, discovered on the first call and kept.
     *
     * @return the metadata, or `null` without an issuer or when they could not be read or trusted.
     * @since 1.0.0
     */
    public suspend fun metadata(): ServerMetadata? = parts.discoverer.metadata()

    /**
     * Asks the server to revoke the refresh token of the source, or its access token when it holds none, by RFC 7009,
     * and forgets its tokens when the server agrees. With a token exchange these are the tokens of the subject and the
     * actor the caller has now, and nothing is held without them. It waits for a running request, but never for a user
     * who signs in.
     *
     * @return how the revocation ended.
     * @since 1.0.0
     */
    public suspend fun revoke(): Revocation =
        seat(isReported = false)?.run { holder.revoke() } ?: Revocation.NothingHeld

    override fun toString(): String = "OAuthTokens($settings)"

    private suspend fun seat(isReported: Boolean): Seat? {
        val exchange = settings.grant as? Grant.TokenExchange ?: return Seat(holder, pair = null)
        val pair = ExchangePair.of(exchange)
        if (pair == null && isReported) {
            parts.events.emit {
                OAuthEvent.Refused(clientId = settings.clientId, grant = exchange.name, reason = NO_SUBJECT)
            }
        }
        return pair?.let { found -> Seat(holders.of(found), found) }
    }

    private data class Seat(val holder: TokenHolder, val pair: ExchangePair?)
}
