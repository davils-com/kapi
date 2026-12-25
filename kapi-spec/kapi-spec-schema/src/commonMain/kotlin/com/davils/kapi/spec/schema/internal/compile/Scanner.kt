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

package com.davils.kapi.spec.schema.internal.compile

import com.davils.kapi.spec.schema.DiagnosticCodes
import com.davils.kapi.spec.schema.internal.Uris
import com.davils.kapi.spec.schema.internal.dialect.Draft
import com.davils.kapi.spec.schema.internal.dialect.Profile
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.violation.ViolationCode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class Scanner(private val session: Session) {
    private val scanning = DeepRecursiveFunction<Located, Unit> { located -> scanned(located) }

    fun scan(target: Target, resource: Int, profile: Profile, isRoot: Boolean) {
        scanning(Located(target = target, resource = resource, profile = profile, isRoot = isRoot))
    }

    private suspend fun DeepRecursiveScope<Located, Unit>.scanned(located: Located) {
        val target = located.target
        val isDone = !session.isStrict && target.entry != null
        if (isDone) return
        if (target.depth > session.limits.maximumSchemaDepth) {
            val message = "The schema is nested deeper than ${session.limits.maximumSchemaDepth} levels"
            session.abort(DiagnosticCodes.LIMIT_EXCEEDED, message, target)
        }
        val members = target.element as? JsonObject
        members?.let { found -> scanned(found, located) }
            ?: session.record(target, located.resource, located.profile)
    }

    private suspend fun DeepRecursiveScope<Located, Unit>.scanned(members: JsonObject, located: Located) {
        val target = located.target
        val effective = profileOf(members, located)
        val own = identified(members = members, target = target, resource = located.resource, profile = effective)
        session.record(target, own, effective)
        anchors(members = members, target = target, resource = own, profile = effective)
        references(members = members, target = target, resource = own)
        children(members, Located(target = target, resource = own, profile = effective))
    }

    private fun profileOf(members: JsonObject, located: Located): Profile {
        val profile = located.profile
        val hasId = profile.draft.idKeyword?.let { it in members } == true
        val isApplied = located.isRoot || (profile.draft.hasVocabularies && hasId)
        val declared = textOf(members[$$"$schema"])?.takeIf { isApplied } ?: return profile
        return session.profileFor(declared)
            ?: throw MetaSchemaNeeded(declared, located.target.child($$"$schema"))
    }

    private fun identified(members: JsonObject, target: Target, resource: Int, profile: Profile): Int {
        val id = idOf(members, profile) ?: return resource
        return identifiedBy(id = id, target = target, resource = resource, profile = profile)
    }

    private fun idOf(members: JsonObject, profile: Profile): String? {
        val keyword = profile.draft.idKeyword ?: return null
        val isIgnored = profile.draft.hasRefOverridingSiblings && $$"$ref" in members
        return textOf(members[keyword])?.takeIf { !isIgnored }
    }

    private fun identifiedBy(id: String, target: Target, resource: Int, profile: Profile): Int {
        val base = session.resources[resource].uri
        val absolute = session.resolve(id, resource, target) ?: return invalidId(id, target, resource)
        val uri = Uris.withoutFragment(absolute)
        val fragment = Uris.fragmentOf(absolute)
        val hasAnchorsInId = profile.draft.hasAnchorsInId
        if (fragment.isNotEmpty() && !hasAnchorsInId) {
            report("The identifier ${SafeText.quoted(id)} must not have a fragment", target, DiagnosticCodes.ID_INVALID)
        }
        val isAnchorOnly = hasAnchorsInId && fragment.isNotEmpty() && uri == base
        val own = resource.takeIf { isAnchorOnly } ?: session.resourceFor(uri, target)
        if (hasAnchorsInId && fragment.isNotEmpty()) session.addAnchor(own, fragment, target)
        return own
    }

    private fun invalidId(id: String, target: Target, resource: Int): Int {
        report("The identifier ${SafeText.quoted(id)} is no URI reference", target, DiagnosticCodes.ID_INVALID)
        return resource
    }

    private fun anchors(members: JsonObject, target: Target, resource: Int, profile: Profile) {
        val draft = profile.draft
        if (!draft.hasVocabularies) return
        val owner = session.resources[resource]
        textOf(
            members[$$"$anchor"],
        )?.let { name -> anchor(name = name, target = target, resource = resource, draft = draft) }
        val dynamic = textOf(members[$$"$dynamicAnchor"])?.takeIf { draft == Draft.Draft202012 }
        dynamic?.let { name ->
            anchor(name = name, target = target, resource = resource, draft = draft)
            owner.dynamicAnchors[name] = target
        }
        val isRecursive = (members[$$"$recursiveAnchor"] as? JsonPrimitive)?.content == "true"
        if (draft == Draft.Draft201909 && isRecursive && owner.target === target) owner.hasRecursiveAnchor = true
    }

    private fun anchor(name: String, target: Target, resource: Int, draft: Draft) {
        val isValid = Anchors.isValid(name, draft)
        if (!isValid) {
            report(
                "The anchor ${SafeText.quoted(name)} is no valid name",
                target,
                DiagnosticCodes.ANCHOR_INVALID,
            )
        }
        if (isValid) session.addAnchor(resource, name, target)
    }

    private fun references(members: JsonObject, target: Target, resource: Int) {
        val keywords = listOf($$"$ref", $$"$dynamicRef", $$"$recursiveRef")
        keywords.forEach { keyword ->
            val value = textOf(members[keyword])
            val absolute = value?.let { session.resolve(it, resource, target) }
            absolute?.let { session.addReference(Uris.withoutFragment(it)) }
        }
    }

    private suspend fun DeepRecursiveScope<Located, Unit>.children(members: JsonObject, parent: Located) {
        members.forEach { [name, value] ->
            val shape = KeywordRules.ruleOf(name, parent.profile)?.shape ?: Shape.None
            child(shape = shape, name = name, value = value, parent = parent)
        }
    }

    private suspend fun DeepRecursiveScope<Located, Unit>.child(
        shape: Shape,
        name: String,
        value: JsonElement,
        parent: Located,
    ) {
        val listed = Shape.List.takeIf { value is JsonArray } ?: Shape.Single
        when (shape) {
            Shape.None -> {
                return
            }

            Shape.Single -> {
                callRecursive(parent.child(name))
            }

            Shape.List -> {
                listed(value, parent.child(name))
            }

            Shape.Map -> {
                mapped(value = value, located = parent.child(name), onlySchemas = false)
            }

            Shape.SingleOrList -> {
                child(shape = listed, name = name, value = value, parent = parent)
            }

            Shape.Dependencies -> {
                mapped(value = value, located = parent.child(name), onlySchemas = true)
            }
        }
    }

    private suspend fun DeepRecursiveScope<Located, Unit>.listed(value: JsonElement, located: Located) {
        val items = value as? JsonArray ?: return
        items.indices.forEach { index -> callRecursive(located.child(index.toString())) }
    }

    private suspend fun DeepRecursiveScope<Located, Unit>.mapped(
        value: JsonElement,
        located: Located,
        onlySchemas: Boolean,
    ) {
        val members = value as? JsonObject ?: return
        members.forEach { [key, item] ->
            val isSkipped = onlySchemas && item is JsonArray
            if (!isSkipped) callRecursive(located.child(key))
        }
    }

    private fun report(message: String, target: Target, code: ViolationCode) {
        if (session.isStrict) session.report(code, message, target)
    }

    private fun textOf(element: JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.content

    private class Located(
        val target: Target,
        val resource: Int,
        val profile: Profile,
        val isRoot: Boolean = false,
    ) {
        fun child(token: String): Located =
            Located(target = target.child(token), resource = resource, profile = profile)
    }
}
