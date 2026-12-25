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

package com.davils.kapi.spec.openapi.read.reference

import com.davils.kaml.core.node.get
import com.davils.kaml.core.node.string
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kaml.document.pointer.at
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.read.Cursor
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal

private const val FRAGMENT: String = "#"

internal object SchemaBases {
    fun entered(cursor: Cursor): Cursor {
        val id = cursor.node[Keys.SCHEMA_ID].string()?.takeUnless { text -> text.startsWith(FRAGMENT) }
        val isRead = cursor.scope.family.isAtLeast(VersionFamily.V31)
        if (id == null || !isRead) return cursor
        val retrieval = cursor.document.uri
        val outer = cursor.base?.uri ?: cursor.scope.baseOf(retrieval)
        val base = SchemaBase(
            document = retrieval,
            place = cursor.place,
            schema = cursor.node,
            id = id,
            uri = UriResolution.selfOf(outer, id.removeSuffix(FRAGMENT)),
        )
        return cursor.within(base)
    }

    fun descended(root: Cursor, pointer: JsonPointer): Cursor? =
        pointer.tokens.fold(root as Cursor?) { cursor, token -> cursor?.let { parent -> step(entered(parent), token) } }

    private fun step(parent: Cursor, token: String): Cursor? {
        val node = parent.node.at(JsonPointer.of(token)) ?: return null
        return parent.child(token, node)
    }
}
