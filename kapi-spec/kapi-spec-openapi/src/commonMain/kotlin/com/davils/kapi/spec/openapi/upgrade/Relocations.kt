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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private const val PATH_LIST: Int = 2
private const val OPERATION_LIST: Int = 3

internal class Relocations {
    private val lists: KeyedMap<Target, List<Int?>> = KeyedMap()

    private val parts: OrderedSet<DocumentUri> = OrderedSet()

    private val swagger: OrderedSet<DocumentUri> = OrderedSet()

    fun upgraded(document: DocumentUri) {
        swagger.add(document)
    }

    fun isPart(document: DocumentUri, root: YamlNode, from: DocumentUri): Boolean {
        val isOwn = document in swagger || root[Keys.OPENAPI] != null
        if (isOwn || (from !in swagger && from !in parts)) return false
        parts.add(document)
        return true
    }

    fun moved(document: DocumentUri, list: JsonPointer, positions: List<Int?>) {
        lists[Target(document, list)] = positions
    }

    fun placeOf(target: Target): JsonPointer? {
        val tokens = target.pointer.tokens
        val end = listEnd(target.pointer)
        val declared = end?.let { index -> Target(target.document, JsonPointer.of(tokens.take(index))) }
        val list = declared?.let(lists::get) ?: return target.pointer
        val position = tokens[end].toIntOrNull()?.let(list::getOrNull)
        return position?.let { index -> JsonPointer.of(tokens.take(end) + index.toString() + tokens.drop(end + 1)) }
    }

    companion object {
        fun listEnd(pointer: JsonPointer): Int? {
            val tokens = pointer.tokens
            val list = listOf(PATH_LIST, OPERATION_LIST).firstOrNull { index ->
                tokens.getOrNull(index) == Keys.PARAMETERS && tokens.size > index + 1
            }
            return list?.takeIf { tokens.first() == Keys.PATHS }?.let { index -> index + 1 }
        }
    }
}
