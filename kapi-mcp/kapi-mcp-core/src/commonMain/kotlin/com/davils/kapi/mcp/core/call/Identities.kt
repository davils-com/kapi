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

package com.davils.kapi.mcp.core.call

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.principal.Principal

/**
 * Tells callers apart.
 *
 * Internal to kapi: the catalog and the server decide with it whether two calls come from the same caller. The object
 * keeps no state and is safe to use from any thread.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object Identities {
    /**
     * Returns what makes [principal] the caller it is: its id, its kind and its tenant, followed by those of everybody
     * it acts for. Somebody who calls through an agent is another caller than somebody who calls themselves. An
     * application that takes tokens of several issuers names the issuer in the id or the tenant, because two issuers
     * may give the same id to different people.
     *
     * @param principal the principal, or `null` for a caller nobody authenticated.
     * @return the identity, empty for a caller nobody authenticated.
     * @since 2.3.0
     */
    public fun of(principal: Principal?): List<List<String?>> =
        principal?.chain.orEmpty().map { link -> listOf(link.id, link.kind.name, link.tenant) }
}
