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
import com.davils.kapi.runtime.core.security.RefreshingTokenSource
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kore.core.failure.attempted

internal object Assertions {
    private const val REJECTED: String = "invalid_grant"

    suspend fun of(grant: Grant.JwtBearer): Secret? = attempted { grant.assertion.token() }.getOrNull()

    suspend fun after(grant: Grant.JwtBearer, assertion: Secret, answer: Answer): Secret? {
        val isRejected = (answer as? Answer.Refused)?.error == REJECTED
        val source = (grant.assertion as? RefreshingTokenSource)?.takeIf { isRejected }
        val isReplaced = attempted { source?.refresh(assertion) }.getOrNull() == true
        if (!isReplaced) return null
        return of(grant)?.takeIf { found -> found != assertion }
    }
}
