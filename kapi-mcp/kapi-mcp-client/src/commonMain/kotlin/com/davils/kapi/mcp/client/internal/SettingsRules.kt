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

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.ConnectionViolationCodes
import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.protocol.client.ClientProfile
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.maxLength
import com.davils.kore.core.validation.notBlank
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.reflect.KProperty
import kotlin.time.Duration

private const val ENDPOINT: String = "must be reached over HTTP; a program needs a line of its own"

private const val HTTP_ONLY: String = "only works for a server behind HTTP"

private const val SECRETS: String = "must be set, because the description of the server names a secret"

private const val RESERVED: String = "must leave the header fields of the protocol and of the login to the connection"

@OptIn(DavilsInternal::class)
internal object SettingsRules {
    private val reserved: Set<String> = setOf(
        "accept",
        "content-type",
        HeaderNames.VERSION.lowercase(),
        HeaderNames.METHOD.lowercase(),
        HeaderNames.NAME.lowercase(),
        HeaderNames.SESSION.lowercase(),
        HeaderNames.LAST_EVENT.lowercase(),
    )

    private val openings: Set<String> = setOf(
        ConnectionSettings::probeTimeout.name,
        ConnectionSettings::openTimeout.name,
    )

    fun check(scope: ValidationScope, settings: ConnectionSettings) {
        scope.texts(settings)
        scope.times(settings)
        scope.endpoint(settings)
    }

    private fun ValidationScope.texts(settings: ConnectionSettings) {
        short(settings::name, settings.name)
        short(settings::clientName, settings.clientName)
        short(settings::clientVersion, settings.clientVersion)
        settings.clientTitle?.let { title -> short(settings::clientTitle, title) }
    }

    private fun ValidationScope.short(property: KProperty<*>, text: String) {
        val isPresent = notBlank(property, text)
        if (isPresent) maxLength(property = property, value = text, maximum = ContributionLimits.MAX_TITLE_LENGTH)
    }

    private fun ValidationScope.times(settings: ConnectionSettings) {
        val times = mapOf<KProperty<*>, Duration>(
            settings::timeout to settings.timeout,
            settings::callTimeout to settings.callTimeout,
            settings::probeTimeout to settings.probeTimeout,
            settings::openTimeout to settings.openTimeout,
            settings::closeTimeout to settings.closeTimeout,
        )
        times.filterValues { time -> !time.isPositive() }.keys.forEach { property ->
            fail(property, "must be above zero", ViolationCode.OUT_OF_RANGE)
        }
        val openings = times.filterKeys { property -> property.name in openings }
        openings.filterValues { time -> time > ClientProfile.MAX_OPENING }.keys.forEach { property ->
            fail(property, "must be at most ${ClientProfile.MAX_OPENING}", ViolationCode.OUT_OF_RANGE)
        }
    }

    private fun ValidationScope.endpoint(settings: ConnectionSettings) {
        when (val endpoint = settings.endpoint) {
            is RemoteEndpoint.Http -> {
                headers(settings, endpoint)
            }

            is RemoteEndpoint.Process -> {
                fail(settings::name, ENDPOINT, ConnectionViolationCodes.ENDPOINT_UNSUPPORTED)
            }

            null -> {
                if (settings.login != null) fail(settings::login, HTTP_ONLY, ConnectionViolationCodes.HTTP_ONLY)
                if (settings.secrets != null) fail(settings::secrets, HTTP_ONLY, ConnectionViolationCodes.HTTP_ONLY)
            }
        }
    }

    private fun ValidationScope.headers(settings: ConnectionSettings, endpoint: RemoteEndpoint.Http) {
        val names = (endpoint.headers.keys + endpoint.secretHeaders.keys).map(String::lowercase)
        val isAuthorized = "authorization" in names && settings.login != null
        val isReserved = names.any { name -> name in reserved || isParameter(name) }
        if (isReserved || isAuthorized) {
            fail(settings::name, RESERVED, ConnectionViolationCodes.HEADER_RESERVED)
        }
        if (endpoint.secretHeaders.isNotEmpty() && settings.secrets == null) {
            fail(settings::secrets, SECRETS, ConnectionViolationCodes.SECRETS_MISSING)
        }
    }

    private fun isParameter(name: String): Boolean = name.startsWith(HeaderNames.PARAMETER_PREFIX.lowercase())
}
