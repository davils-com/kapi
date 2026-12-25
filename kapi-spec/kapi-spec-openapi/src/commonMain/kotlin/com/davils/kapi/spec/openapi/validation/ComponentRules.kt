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

package com.davils.kapi.spec.openapi.validation

import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.model.component.Components

internal object ComponentRules {
    private const val SYMBOLS: String = "._-"

    fun check(scope: RuleScope) {
        scope.all<Components>().forEach { components ->
            val named = entriesOf(components).filterNot { [key, _] -> isName(key) }
            named.forEach { [key, location] ->
                val message = "The component name '$key' may only hold letters, digits, dots, hyphens and underscores"
                scope.reportAt(DiagnosticCodes.COMPONENT_NAME, message, location ?: components.location)
            }
        }
    }

    private fun entriesOf(components: Components): List<Pair<String, Location?>> {
        val written = components.schemas.map { [name, schema] -> name to schema.location }
        val sections = listOf(
            components.responses,
            components.parameters,
            components.examples,
            components.requestBodies,
            components.headers,
            components.securitySchemes,
            components.links,
            components.callbacks,
            components.mediaTypes,
        )
        val items = components.pathItems.map { [name, item] -> name to item.location }
        val others = sections.flatMap { section -> section.map { [name, value] -> name to locationOf(value) } }
        return written + others + items
    }

    private fun locationOf(component: Referable<*>): Location? = when (component) {
        is Referable.Inline -> component.value.location
        is Referable.Referenced -> component.reference.location
    }

    fun isName(key: String): Boolean = key.isNotEmpty() && key.all(::isNameCharacter)

    private fun isNameCharacter(character: Char): Boolean {
        val isLetter = character in 'a'..'z' || character in 'A'..'Z'
        return isLetter || character in '0'..'9' || character in SYMBOLS
    }
}
