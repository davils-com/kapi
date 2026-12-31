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

package com.davils.kapi.spec.openapi.bundle

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kore.core.annotation.DavilsInternal

internal class MappedTargets(private val document: Document, private val place: DocumentUri) {
    fun of(schema: SchemaDefinition, text: String): Target? {
        val origin = schema.location?.document ?: place
        val self = document.self?.takeIf { origin == place }
        val base = self?.let { written -> UriResolution.selfOf(origin, written) } ?: origin
        val target = UriResolution.parse(text)?.let { reference -> UriResolution.target(base, reference) }
        return target?.let { found -> placed(found, origin, base) }
    }

    private fun placed(target: Target, origin: DocumentUri, base: DocumentUri): Target {
        val document = origin.takeIf { target.document == base } ?: target.document
        return Target(document, target.pointer)
    }
}
