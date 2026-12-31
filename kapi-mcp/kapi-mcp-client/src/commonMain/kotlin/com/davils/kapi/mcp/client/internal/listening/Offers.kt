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

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val RESOURCES: String = "resources"

internal class Offers(private val capabilities: JsonObject) {
    private val lists: Set<String> =
        areas.filterKeys { area -> isDeclared(area = area, ability = "listChanged") }.values.toSet()

    val areResourcesTold: Boolean = isDeclared(area = RESOURCES, ability = "subscribe")

    fun within(wish: Wish): Wish = Wish(
        lists = wish.lists.intersect(lists),
        resources = wish.resources.takeIf { areResourcesTold }.orEmpty(),
    )

    private fun isDeclared(area: String, ability: String): Boolean {
        val declared = capabilities[area] as? JsonObject
        return declared?.get(ability) == JsonPrimitive(true)
    }

    private companion object {
        private val areas: Map<String, String> = mapOf(
            "tools" to MethodNames.TOOLS_CHANGED,
            "prompts" to MethodNames.PROMPTS_CHANGED,
            RESOURCES to MethodNames.RESOURCES_CHANGED,
        )
    }
}
