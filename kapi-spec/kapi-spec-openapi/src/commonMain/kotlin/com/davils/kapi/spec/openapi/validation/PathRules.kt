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

package com.davils.kapi.spec.openapi.validation

import com.davils.kapi.spec.core.collection.groupByKeyed
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.parameter.ParameterPlacement
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.path.PathTemplate
import com.davils.kapi.spec.openapi.model.path.Placeholders
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private const val PLACEHOLDER: String = "{}"

internal object PathRules {
    private val braces: CharArray = charArrayOf('{', '}')

    private val delimiters: Set<Char> = setOf('?', '#')

    fun check(scope: RuleScope) {
        val paths = scope.document.paths
        val items = paths?.items.orEmpty()
        items.forEach { [template, item] -> path(scope, template, scope.resolve(item)) }
        val alike = items.entries.groupByKeyed { [template, _] -> replaced(template, PLACEHOLDER) }
        val ambiguous = alike.values.flatMap { same -> same.drop(1) }
        ambiguous.forEach { [template, item] ->
            val message = "The path $template differs from another path only by the names of its parameters"
            scope.report(DiagnosticCodes.PATH_AMBIGUOUS, message, item)
        }
    }

    private fun path(scope: RuleScope, template: PathTemplate, item: PathItem) {
        val names = template.parameters
        val rest = replaced(template, "")
        val isBroken = rest.indexOfAny(braces) >= 0 || OrderedSet(names).size < names.size
        if (isBroken) {
            val message = "The path $template must name every parameter once between a pair of braces"
            return scope.report(DiagnosticCodes.PATH_TEMPLATE, message, item)
        }
        val character = rest.firstOrNull(::isRefused)
        if (character != null) {
            val message = "The path $template holds ${shownCharacter(character)}, which must be percent-encoded"
            scope.report(DiagnosticCodes.PATH_CHARACTER, message, item)
        }
        val parameters = PathParameters(scope, template, declared(scope, item.parameters))
        val operations = item.operations.values + item.additionalOperations.values
        operations.forEach { operation -> parameters.check(operation, declared(scope, operation.parameters)) }
    }

    private fun declared(scope: RuleScope, parameters: List<Referable<Parameter>>): Set<String> {
        val resolved = scope.parametersOf(parameters)
        val inPath = resolved.filter { parameter -> parameter.placement == ParameterPlacement.Path }
        return OrderedSet(inPath.map(Parameter::name))
    }

    private fun isRefused(character: Char): Boolean =
        character in delimiters || character.isWhitespace() || character.isISOControl()

    private fun shownCharacter(character: Char): String {
        if (character in delimiters) return "the character $character"
        return "white space or a control character"
    }

    private fun replaced(template: PathTemplate, replacement: String): String =
        Placeholders.replaced(text = template.value, stops = Placeholders.PATH_STOPS, replacement = replacement)
}
