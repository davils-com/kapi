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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.compatibility.AlternativeMatching
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.security.ApiKeyScheme
import com.davils.kapi.spec.openapi.model.security.HttpScheme
import com.davils.kapi.spec.openapi.model.security.MutualTlsScheme
import com.davils.kapi.spec.openapi.model.security.OAuth2Scheme
import com.davils.kapi.spec.openapi.model.security.OAuthFlow
import com.davils.kapi.spec.openapi.model.security.OpenIdConnectScheme
import com.davils.kapi.spec.openapi.model.security.SecurityScheme
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private const val JOINER: String = "+"

internal object SecurityComparison {
    fun requirements(context: Context, name: String, operations: Both<Operation>) {
        val old = operations.before.security ?: context.baseline.document.security
        val new = operations.after.security ?: context.candidate.document.security
        val before = old.map { requirement -> SecurityAlternative.of(context.baseline.document, requirement) }
        val after = new.map { requirement -> SecurityAlternative.of(context.candidate.document, requirement) }
        val isOpenBefore = isOpen(before)
        val isOpenAfter = isOpen(after)
        if (isOpenBefore && !isOpenAfter) {
            context.report(
                rule = "security-added",
                impacts = clientBreaking,
                message = "The operation $name requires security",
                before = operations.before,
                after = operations.after,
            )
        }
        if (!isOpenBefore && isOpenAfter) {
            context.report(
                rule = "security-removed",
                impacts = providerBreaking,
                message = "The operation $name no longer requires security",
                before = operations.before,
                after = operations.after,
            )
        }
        if (isOpenBefore == isOpenAfter) {
            val requirements = Both(before = before.filterNot(::isEmpty), after = after.filterNot(::isEmpty))
            alternatives(context = context, name = name, requirements = requirements, operations = operations)
        }
    }

    fun schemes(context: Context) {
        val before = context.baseline.document.components
            ?.securitySchemes
            .orEmpty()
        val after = context.candidate.document.components
            ?.securitySchemes
            .orEmpty()
        before.forEach { [name, referable] ->
            val old = context.baseline.document.resolve<SecurityScheme>(referable)
            val new = after[name]?.let { found -> context.candidate.document.resolve<SecurityScheme>(found) }
            if (old == null || new == null || signatureOf(old) == signatureOf(new)) return@forEach
            context.report(
                rule = "security-scheme-changed",
                impacts = bothBreaking,
                message = "The security scheme ${shown(name)} changes how a request carries its credentials",
                before = old,
                after = new,
            )
        }
    }

    private fun alternatives(
        context: Context,
        name: String,
        requirements: Both<List<SecurityAlternative>>,
        operations: Both<Operation>,
    ) {
        val [before, after] = requirements
        context.spend(before.size + after.size)
        val matching = AlternativeMatching(
            baseline = before,
            candidate = after,
            identity = ::identityOf,
            name = ::nameOf,
        )
        matching.removed.forEach { requirement ->
            context.report(
                rule = "security-requirement-removed",
                impacts = clientBreaking,
                message = "The operation $name no longer accepts the security ${labelOf(requirement)}",
                before = requirement.requirement,
                after = operations.after,
            )
        }
        matching.added.forEach { requirement ->
            context.report(
                rule = "security-requirement-added",
                impacts = providerBreaking,
                message = "The operation $name now also accepts the security ${labelOf(requirement)}",
                before = operations.before,
                after = requirement.requirement,
            )
        }
        matching.changed.forEach { [old, new] -> scopes(context, name, Both(before = old, after = new)) }
    }

    private fun scopes(context: Context, name: String, requirements: Both<SecurityAlternative>) {
        val old = requirements.before.schemes
        val new = requirements.after.schemes
        old.forEach { [scheme, scopes] ->
            val before = OrderedSet(scopes)
            val after = OrderedSet(new[scheme].orEmpty())
            val label = "$name with ${shown(scheme)}"
            val added = after.filterNot { scope -> scope in before }
            val removed = before.filterNot { scope -> scope in after }
            if (added.isNotEmpty()) {
                context.report(
                    rule = "security-scope-added",
                    impacts = clientBreaking,
                    message = "The security of $label also needs the scopes ${shownAll(added)}",
                    before = requirements.before.requirement,
                    after = requirements.after.requirement,
                )
            }
            if (removed.isNotEmpty()) {
                context.report(
                    rule = "security-scope-removed",
                    impacts = providerBreaking,
                    message = "The security of $label no longer needs the scopes ${shownAll(removed)}",
                    before = requirements.before.requirement,
                    after = requirements.after.requirement,
                )
            }
        }
    }

    private fun shownAll(scopes: Collection<String>): String = scopes.joinToString(transform = ::shown)

    private fun isOpen(requirements: List<SecurityAlternative>): Boolean =
        requirements.isEmpty() || requirements.any(::isEmpty)

    private fun isEmpty(requirement: SecurityAlternative): Boolean = requirement.schemes.isEmpty()

    private fun nameOf(requirement: SecurityAlternative): String {
        val names = requirement.schemes.keys
        return names.sorted().joinToString(separator = "") { name -> identified(requirement, name) }
    }

    private fun identityOf(requirement: SecurityAlternative): String {
        val names = requirement.schemes.keys
        return names.sorted().joinToString(JOINER) { name ->
            val scopes = OrderedSet(requirement.schemes[name].orEmpty())
            identified(requirement, name) + scopes.sorted().joinToString(separator = "", transform = ::measured)
        }
    }

    private fun identified(requirement: SecurityAlternative, name: String): String {
        val signature = requirement.foreign[name]?.let(::signatureOf)
        return measured(name) + signature?.let(::measured).orEmpty()
    }

    private fun measured(text: String): String = "${text.length}:$text"

    private fun labelOf(requirement: SecurityAlternative): String {
        val schemes = requirement.schemes.entries
        return schemes.joinToString(" and ") { [name, scopes] ->
            val needed = " for the scopes ${shownAll(scopes)}".takeIf { scopes.isNotEmpty() }
            shown(name) + needed.orEmpty()
        }
    }

    private fun signatureOf(scheme: SecurityScheme): String = when (scheme) {
        is ApiKeyScheme -> "apiKey ${scheme.placement.keyword} ${scheme.name}"
        is HttpScheme -> "http ${scheme.scheme.lowercase()}"
        is OAuth2Scheme -> "oauth2 " + (listOf(scheme.oauth2MetadataUrl) + flowsOf(scheme)).joinToString()
        is OpenIdConnectScheme -> "openIdConnect ${scheme.openIdConnectUrl}"
        is MutualTlsScheme -> "mutualTLS"
    }

    private fun flowsOf(scheme: OAuth2Scheme): List<String> {
        val flows = scheme.flows
        val all = listOf(flows.implicit, flows.password, flows.clientCredentials, flows.authorizationCode)
        return (all + flows.deviceAuthorization).map { flow -> flow?.let(::endpointsOf).orEmpty() }
    }

    private fun endpointsOf(flow: OAuthFlow): String =
        listOf(flow.authorizationUrl, flow.deviceAuthorizationUrl, flow.tokenUrl).joinToString()
}
