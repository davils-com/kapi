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

package com.davils.kapi.spec.asyncapi.compatibility

import com.davils.kapi.spec.asyncapi.model.security.SecurityScheme
import com.davils.kapi.spec.asyncapi.resolve
import com.davils.kapi.spec.core.compatibility.AlternativeMatching
import com.davils.kapi.spec.core.compatibility.Impact
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class SecurityComparison(private val context: Context) {
    fun schemes() {
        val before = context.baseline.document
        val after = context.candidate.document
        val old = before.components?.securitySchemes.orEmpty()
        val new = after.components?.securitySchemes.orEmpty()
        context.log.spend((old.size + new.size).toLong())
        old.forEach { [name, referable] ->
            val scheme = before.resolve(referable)
            val found = new[name]?.let { candidate -> after.resolve(candidate) }
            if (scheme != null && found != null) scheme(name, Both(before = scheme, after = found))
        }
    }

    fun compare(label: String, requirements: Both<List<Referable<SecurityScheme>>>, owners: Both<Element>) {
        val isOpenBefore = requirements.before.isEmpty()
        val isOpenAfter = requirements.after.isEmpty()
        if (isOpenBefore && !isOpenAfter) {
            val message = "$label requires security"
            report(rule = "added", impacts = clientBreaking, message = message, owners = owners)
        }
        if (!isOpenBefore && isOpenAfter) {
            val message = "$label no longer requires security"
            report(rule = "removed", impacts = providerBreaking, message = message, owners = owners)
        }
        if (!isOpenBefore && !isOpenAfter) alternatives(label = label, requirements = requirements, owners = owners)
    }

    private fun alternatives(
        label: String,
        requirements: Both<List<Referable<SecurityScheme>>>,
        owners: Both<Element>,
    ) {
        val old = requirements.before
        val new = requirements.after
        context.log.spend((old.size + new.size).toLong())
        val matching = AlternativeMatching(
            baseline = old.mapNotNull { referable -> demandOf(context.baseline, referable) },
            candidate = new.mapNotNull { referable -> demandOf(context.candidate, referable) },
            identity = Demand::identity,
            name = Demand::name,
        )
        matching.removed.forEach { demand ->
            val message = "$label no longer accepts the security ${labelOf(demand)}"
            val places = Both(before = demand.scheme, after = owners.after)
            report(rule = "requirement-removed", impacts = clientBreaking, message = message, owners = places)
        }
        matching.added.forEach { demand ->
            val message = "$label now also accepts the security ${labelOf(demand)}"
            val places = Both(before = owners.before, after = demand.scheme)
            report(rule = "requirement-added", impacts = providerBreaking, message = message, owners = places)
        }
        matching.changed.forEach { [before, after] ->
            scheme(before.name, Both(before = before.scheme, after = after.scheme))
            scopes(label = label, demands = Both(before = before, after = after), owners = owners)
        }
    }

    private fun scheme(name: String, schemes: Both<SecurityScheme>) {
        val [before, after] = schemes
        if (Demand.signatureOf(before) == Demand.signatureOf(after)) return
        val message = "The security scheme ${shown(name)} changes how a request carries its credentials"
        val owners = Both<Element>(before = before, after = after)
        report(rule = "scheme-changed", impacts = bothBreaking, message = message, owners = owners)
    }

    private fun scopes(label: String, demands: Both<Demand>, owners: Both<Element>) {
        val before = OrderedSet(demands.before.scopes)
        val after = OrderedSet(demands.after.scopes)
        val added = after.filterNot { scope -> scope in before }
        val removed = before.filterNot { scope -> scope in after }
        val subject = "$label with ${shown(demands.after.name)}"
        if (added.isNotEmpty()) {
            val message = "$subject also needs the scopes ${shownAll(added)}"
            report(rule = "scope-added", impacts = clientBreaking, message = message, owners = owners)
        }
        if (removed.isNotEmpty()) {
            val message = "$subject no longer needs the scopes ${shownAll(removed)}"
            report(rule = "scope-removed", impacts = providerBreaking, message = message, owners = owners)
        }
    }

    private fun demandOf(side: Side, referable: Referable<SecurityScheme>): Demand? {
        val scheme = side.resolve<SecurityScheme>(referable) ?: return null
        val name = when (referable) {
            is Referable.Inline -> scheme.type.keyword
            is Referable.Referenced -> ChannelUse.keyOf(referable.reference)
        }
        return Demand(name = name, scheme = scheme)
    }

    private fun labelOf(demand: Demand): String {
        val scopes = " for the scopes ${shownAll(demand.scopes)}".takeIf { demand.scopes.isNotEmpty() }
        return shown(demand.name) + scopes.orEmpty()
    }

    private fun shownAll(scopes: Collection<String>): String = scopes.joinToString(transform = ::shown)

    private fun report(rule: String, impacts: Pair<Impact, Impact>, message: String, owners: Both<Element>) {
        context.report(
            rule = "security-$rule",
            impacts = impacts,
            message = message,
            before = owners.before,
            after = owners.after,
        )
    }
}
