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
import com.davils.kapi.spec.schema.internal.Address
import com.davils.kapi.spec.schema.internal.evaluate.Graph
import com.davils.kapi.spec.schema.internal.evaluate.Keyword
import com.davils.kapi.spec.schema.internal.evaluate.Node
import com.davils.kapi.spec.schema.internal.evaluate.ResourceInfo
import com.davils.kapi.spec.schema.internal.keyword.FalseKeyword
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal class NodeFactory(private val session: Session, private val load: suspend () -> Unit) {
    private val nodes = ArrayList<Node?>()

    private val pending = ArrayDeque<Pair<Int, Target>>()

    private var isTrackingAnnotations: Boolean = false

    fun nodeAt(target: Target): Int = target.node ?: allocated(target)

    fun constant(value: Boolean, resource: Int, address: Address): Int {
        val index = reserved(null)
        val keywords = listOf(FalseKeyword()).takeIf { !value }
        nodes[index] = Node(resource, address, keywords.orEmpty())
        return index
    }

    suspend fun compileAll() {
        var handled = 0
        drain()
        while (handled < session.located.size) {
            val target = session.located[handled]
            handled++
            if (Flags.isSchema(target)) nodeAt(target)
            drain()
        }
    }

    fun graph(): Graph {
        val compiled = nodes.filterNotNull()
        val resources = session.resources.map { resource -> infoOf(resource) }
        return Graph(compiled, resources, isTrackingAnnotations)
    }

    private fun infoOf(resource: Resource): ResourceInfo {
        val anchors = OrderedMap<String, Int>()
        resource.dynamicAnchors.entries.forEach { [name, target] ->
            anchors[name] = nodeAt(target)
        }
        val root = nodeAt(resource.target).takeIf { resource.hasRecursiveAnchor }
        return ResourceInfo(resource.uri, anchors, root)
    }

    private fun allocated(target: Target): Int {
        val index = reserved(target)
        target.node = index
        pending.addLast(index to target)
        return index
    }

    private fun reserved(target: Target?): Int {
        val maximum = session.limits.maximumSubschemas
        if (nodes.size >= maximum) {
            session.abort(DiagnosticCodes.LIMIT_EXCEEDED, "The schema has more than $maximum subschemas", target)
        }
        nodes += null
        return nodes.size - 1
    }

    private suspend fun drain() {
        while (pending.isNotEmpty()) {
            val [index, target] = pending.removeFirst()
            nodes[index] = compiled(target)
        }
    }

    private suspend fun compiled(target: Target): Node {
        val element = checkNotNull(target.element) { "A subschema is compiled only where a value is" }
        val entry = target.entry ?: loaded(target)
        val keywords = keywordsOf(element, target, entry)
        isTrackingAnnotations = isTrackingAnnotations || keywords.any { it.isUnevaluated }
        return Node(entry.resource, session.addressOf(entry.resource, target), keywords)
    }

    private fun keywordsOf(element: JsonElement, target: Target, entry: LocationEntry): List<Keyword> {
        val members = element as? JsonObject ?: return flagKeywords(element, target, entry)
        val context = KeywordContext(
            factory = this,
            session = session,
            target = target,
            members = members,
            resource = entry.resource,
            profile = entry.profile,
        )
        val isOverridden = entry.profile.draft.hasRefOverridingSiblings && $$"$ref" in members
        val names = listOf($$"$ref").takeIf { isOverridden } ?: members.keys
        val keywords = names.mapNotNull { name ->
            val rule = KeywordRules.ruleOf(name, entry.profile)
            rule?.compile?.invoke(context, members.getValue(name))
        }
        return keywords.sortedBy { it.isUnevaluated }
    }

    private fun flagKeywords(element: JsonElement, target: Target, entry: LocationEntry): List<Keyword> {
        val isTrue = Flags.of(element)
        val isAllowed = isTrue != null && entry.profile.draft.areBooleanSchemasAllowed
        if (!isAllowed) {
            session.report(DiagnosticCodes.NOT_A_SCHEMA, "The value is no schema of the dialect", target)
        }
        val keywords = listOf(FalseKeyword()).takeIf { isTrue == false }
        return keywords.orEmpty()
    }

    private suspend fun loaded(target: Target): LocationEntry {
        val entry = detached(target)
        load()
        return entry
    }

    private fun detached(target: Target): LocationEntry {
        val [resource, profile] = ancestorOf(target)
        val isStrict = session.isStrict
        session.isStrict = false
        val scanned = runCatching {
            Scanner(session).scan(target = target, resource = resource, profile = profile, isRoot = false)
        }
        session.isStrict = isStrict
        val failure = scanned.exceptionOrNull()
        failure?.takeIf { it !is MetaSchemaNeeded }?.let { throw it }
        return target.entry ?: LocationEntry(resource, profile)
    }

    private fun ancestorOf(target: Target): LocationEntry {
        val ancestors = generateSequence(target.parent, Target::parent)
        val entry = ancestors.firstNotNullOfOrNull(Target::entry)
        return checkNotNull(entry) { "The root of a document is always located" }
    }
}
