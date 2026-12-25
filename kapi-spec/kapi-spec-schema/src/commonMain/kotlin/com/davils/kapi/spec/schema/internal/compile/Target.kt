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

import com.davils.kapi.spec.schema.internal.Trail
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal class Target private constructor(
    val document: Int,
    val parent: Target?,
    val trail: Trail?,
    val depth: Int,
    val element: JsonElement?,
) {
    var entry: LocationEntry? = null

    var node: Int? = null

    var resource: Int? = null

    private var children: OrderedMap<String, Target>? = null

    constructor(document: Int, root: JsonElement) : this(
        document = document,
        parent = null,
        trail = null,
        depth = 0,
        element = root,
    )

    fun child(token: String): Target {
        val known = children ?: OrderedMap<String, Target>().also { created -> children = created }
        return known[token] ?: created(token).also { child -> known[token] = child }
    }

    fun find(token: String): Target? = elementOf(token)?.let { child(token) }

    fun isWithin(other: Target): Boolean {
        var current: Target? = this
        while (current != null && current.depth > other.depth) current = current.parent
        return current === other
    }

    private fun created(token: String): Target = Target(
        document = document,
        parent = this,
        trail = Trail(trail, token),
        depth = depth + 1,
        element = elementOf(token),
    )

    private fun elementOf(token: String): JsonElement? {
        val member = (element as? JsonObject)?.get(token)
        val array = element as? JsonArray
        val index = array?.let { indexOf(token) }
        return member ?: index?.let { array.getOrNull(it) }
    }

    private fun indexOf(token: String): Int? {
        val isCanonical = token.isNotEmpty() && token.all { it in '0'..'9' } && (token == "0" || !token.startsWith('0'))
        return token.takeIf { isCanonical }?.toIntOrNull()
    }
}
