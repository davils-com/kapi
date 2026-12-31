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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.request.Request
import com.davils.kapi.runtime.server.security.Authorization
import com.davils.kapi.runtime.server.security.AuthorizationAttempt
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kore.core.failure.attempted

internal class Gate(
    private val authorizers: Map<String, Authorizer>,
    realm: String,
    private val attempts: FailedAttempts? = null,
) {
    private val challenges = Challenges(realm)

    suspend fun admit(
        security: List<List<SchemeUse>>,
        request: Request,
        outages: Outages,
        resourceMetadata: String? = null,
    ): Admission {
        val wait = attempts?.waitOf(request)?.takeIf { isPresented(security, request) }
        return wait?.let(Admission::Limited) ?: decided(
            security = security,
            request = request,
            outages = outages,
            resourceMetadata = resourceMetadata,
        )
    }

    private fun isPresented(security: List<List<SchemeUse>>, request: Request): Boolean =
        security.flatten().any { use -> CredentialReader.presentedOf(use.source, request) != null }

    private suspend fun decided(
        security: List<List<SchemeUse>>,
        request: Request,
        outages: Outages,
        resourceMetadata: String?,
    ): Admission {
        val tried = mutableListOf<List<Attempt>>()
        val credentialed = security.filter(List<SchemeUse>::isNotEmpty)
        val granted = credentialed.firstNotNullOfOrNull { alternative ->
            val made = attempt(alternative, request)
            made?.let { found -> tried += found }
            made?.let(::grantOf)
        }
        val made = tried.flatten()
        made.mapNotNull(Attempt::failure).forEach(outages::reported)
        if (made.any { attempt -> attempt.outcome is Authorization.Denied }) attempts?.count(request)
        return granted ?: open(security, tried) ?: refused(security, made, resourceMetadata)
    }

    private fun grantOf(attempts: List<Attempt>): Admission.Granted? {
        val principals = attempts.associate { attempt ->
            val grant = attempt.outcome as? Authorization.Granted ?: return null
            attempt.use.scheme to grant.principal
        }
        return Admission.Granted(principals.values.first(), principals)
    }

    private fun open(security: List<List<SchemeUse>>, tried: List<List<Attempt>>): Admission? {
        val isUndecided = tried.any { attempts ->
            attempts.all { attempt -> attempt.failure != null || attempt.outcome is Authorization.Granted }
        }
        val isOpen = security.isEmpty() || security.any(List<SchemeUse>::isEmpty)
        return Admission.Unavailable.takeIf { isUndecided } ?: Admission.Granted(principal = null).takeIf { isOpen }
    }

    private fun refused(
        security: List<List<SchemeUse>>,
        attempts: List<Attempt>,
        resourceMetadata: String?,
    ): Admission {
        val forbidden = attempts.firstNotNullOfOrNull { attempt ->
            (attempt.outcome as? Authorization.Forbidden)?.let { found -> attempt.use to found }
        }
        val denials = attempts.mapNotNull { attempt ->
            (attempt.outcome as? Authorization.Denied)?.let { denial -> attempt.use.scheme to denial }
        }
        val headers = forbidden?.let { [use, found] -> challenges.forbidden(use, found, resourceMetadata) }
            ?: challenges.unauthorized(security.flatten(), denials.toMap(), resourceMetadata)
        return Admission.Refused(isForbidden = forbidden != null, challenges = headers)
    }

    private suspend fun attempt(alternative: List<SchemeUse>, request: Request): List<Attempt>? {
        val credentials = alternative.map { use -> CredentialReader.presentedOf(use.source, request) }
        if (null in credentials) return null
        return alternative.zip(credentials.filterNotNull()).map { [use, credential] ->
            val attempt = AuthorizationAttempt(
                scheme = use.scheme,
                credential = credential,
                scopes = use.scopes,
                request = request,
            )
            val authorizer = authorizers[use.scheme] ?: Authorizer.DenyAll
            Attempt(use, attempted { authorizer.authorize(attempt) })
        }
    }
}
