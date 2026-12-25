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

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.document.pointer.at
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.uri.UriReference

internal class SchemaBase(
    private val document: DocumentUri,
    private val place: Place,
    private val schema: YamlNode,
    val id: String,
    val uri: DocumentUri?,
) {
    fun target(reference: UriReference): Target? {
        val pointer = UriResolution.pointerOf(reference)?.takeIf { isFragment(reference) }
        val found = pointer?.takeIf { inner -> schema.at(inner) != null } ?: return null
        val whole = found.tokens.fold(place, Place::child)
        return Target(document, whole.pointer)
    }

    fun agreesWith(resolved: DocumentUri, reference: UriReference): Boolean {
        val own = uri?.let { base -> UriResolution.documentOf(base, reference) }
        val isSame = own == resolved && !isFragment(reference)
        return isSame || reference.isAbsolute
    }

    private fun isFragment(reference: UriReference): Boolean {
        val isPathless = reference.path.isEmpty() && reference.query == null
        return isPathless && reference.scheme == null && reference.authority == null
    }
}
