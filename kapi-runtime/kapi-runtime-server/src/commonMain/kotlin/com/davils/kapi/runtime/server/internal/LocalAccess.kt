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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.local.LocalOrigin
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.currentCoroutineContext

internal class LocalAccess(
    private val gate: Gate,
    private val security: List<List<SchemeUse>>,
    private val schemes: Map<String, String>,
) : Access {
    private val isOpen: Boolean = security.isEmpty() || security.any(List<SchemeUse>::isEmpty)

    override suspend fun admit(request: Request, outages: Outages): Admission =
        when (val origin = currentCoroutineContext()[LocalOrigin]) {
            null -> Admission.Granted(principal = null).takeIf { isOpen } ?: unknown
            is LocalOrigin.Vouched -> vouched(origin)
            is LocalOrigin.Arrived -> arrived(origin, outages)
        }

    private fun vouched(origin: LocalOrigin.Vouched): Admission {
        val granted = security.filter(List<SchemeUse>::isNotEmpty).firstOrNull { uses ->
            uses.all { use -> use.scheme in schemes && origin.scopes.containsAll(use.scopes) }
        }
        val principals = granted.orEmpty().associate { use -> use.scheme to origin.principal }
        return Admission.Granted(origin.principal, principals).takeIf { granted != null || isOpen } ?: forbidden
    }

    private suspend fun arrived(origin: LocalOrigin.Arrived, outages: Outages): Admission {
        val offered = origin.security.flatten().associateBy(SchemeUse::scheme)
        val translated = security.mapNotNull { uses -> translated(uses, offered) }
        if (translated.isEmpty() && !isOpen) return forbidden
        return named(gate.admit(translated, origin.request, outages))
    }

    private fun translated(uses: List<SchemeUse>, offered: Map<String, SchemeUse>): List<SchemeUse>? {
        val found = uses.mapNotNull { use ->
            val own = schemes[use.scheme]?.let(offered::get)
            own?.let { carrier -> SchemeUse(scheme = carrier.scheme, source = carrier.source, scopes = use.scopes) }
        }
        return found.takeIf { found.size == uses.size }
    }

    private fun named(admission: Admission): Admission {
        if (admission !is Admission.Granted) return admission
        val used = schemes.filterValues(admission.principals::containsKey)
        return Admission.Granted(
            admission.principal,
            used.mapValues { [_, carrier] -> admission.principals.getValue(carrier) },
        )
    }

    private companion object {
        val unknown: Admission = Admission.Refused(isForbidden = false, challenges = emptyList())

        val forbidden: Admission = Admission.Refused(isForbidden = true, challenges = emptyList())
    }
}
