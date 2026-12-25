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

import com.davils.kapi.spec.schema.internal.Uris
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap

internal class Resource(val index: Int, var uri: String, val target: Target) {
    var hasRecursiveAnchor: Boolean = false

    val anchors: OrderedMap<String, Target> = OrderedMap()

    val dynamicAnchors: OrderedMap<String, Target> = OrderedMap()

    fun targetOf(fragment: String): Target? {
        if (fragment.isEmpty()) return target
        val isPointer = fragment.startsWith("/")
        val tokens = Uris.pointerOf(fragment).takeIf { isPointer }
        val pointed = tokens?.fold<String, Target?>(target) { target, token -> target?.find(token) }
        return pointed ?: anchors[fragment].takeIf { !isPointer }
    }
}
