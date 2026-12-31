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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kore.core.annotation.DavilsInternal

private val methods: Map<DefinitionKind, String> = mapOf(
    DefinitionKind.Tool to MethodNames.TOOLS_CHANGED,
    DefinitionKind.Prompt to MethodNames.PROMPTS_CHANGED,
    DefinitionKind.Resource to MethodNames.RESOURCES_CHANGED,
    DefinitionKind.Template to MethodNames.RESOURCES_CHANGED,
)

internal data class Wish(val lists: Set<String>, val resources: Set<String>) {
    companion object {
        val NONE: Wish = Wish(emptySet(), emptySet())

        fun of(kinds: Set<DefinitionKind>, resources: Set<String>): Wish =
            Wish(kinds.mapNotNull(methods::get).toSet(), resources)

        fun of(filter: SubscriptionFilter): Wish = Wish(lists = filter.lists, resources = filter.resources.toSet())
    }
}

internal val Wish.isEmpty: Boolean get() = this == Wish.NONE

internal operator fun Wish.contains(other: Wish): Boolean =
    lists.containsAll(other.lists) && resources.containsAll(other.resources)

internal infix fun Wish.within(other: Wish): Wish =
    Wish(lists = lists.intersect(other.lists), resources = resources.intersect(other.resources))

internal fun Wish.toFilter(): SubscriptionFilter = SubscriptionFilter(lists, resources.toList())
