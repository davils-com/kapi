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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.core.collection.groupByKeyed
import com.davils.kapi.spec.core.collection.toKeyedMap
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.security.SecurityRequirement
import com.davils.kapi.spec.openapi.model.security.SecurityScheme
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

private const val COMPONENT_DEPTH: Int = 3

private val componentPath: List<String> = listOf(Keys.COMPONENTS, Keys.SECURITY_SCHEMES)

internal class SecurityAlternative private constructor(
    val requirement: SecurityRequirement,
    val schemes: Map<String, List<String>>,
    val foreign: Map<String, SecurityScheme>,
) {
    companion object {
        fun of(document: Document, requirement: SecurityRequirement): SecurityAlternative {
            val foreign = requirement.references.filterKeys { key -> nameOf(document, requirement, key) == key }
            val resolved = foreign.entries.mapNotNull { [key, reference] ->
                (document.resolve(reference) as? SecurityScheme)?.let { scheme -> key to scheme }
            }
            val named = requirement.schemes.entries.groupByKeyed { [key, _] -> nameOf(document, requirement, key) }
            return SecurityAlternative(
                requirement = requirement,
                schemes = named.entries.associateKeyed { [name, entries] -> name to entries.flatMap { it.value } },
                foreign = resolved.toKeyedMap(),
            )
        }

        private fun nameOf(document: Document, requirement: SecurityRequirement, key: String): String {
            val target = requirement.references[key]?.target
            val tokens = target?.run { pointer.tokens }.orEmpty()
            val isLocal = target != null && target.document == document.location?.document
            val isComponent = tokens.size == COMPONENT_DEPTH && tokens.take(2) == componentPath
            return tokens.lastOrNull()?.takeIf { isLocal && isComponent } ?: key
        }
    }
}
