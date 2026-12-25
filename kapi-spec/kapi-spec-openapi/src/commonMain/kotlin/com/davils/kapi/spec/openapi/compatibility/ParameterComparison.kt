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
import com.davils.kapi.spec.core.compatibility.Direction
import com.davils.kapi.spec.core.compatibility.Impact
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.parameter.ParameterPlacement
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kore.core.annotation.DavilsInternal

private const val SEPARATOR: String = "#"

private const val UNPLACED: Int = -1

private const val STEPS_PER_PARAMETER: Int = 4

internal class ParameterComparison(private val context: Context) {
    fun compare(name: String, paths: Both<Path>, operations: Both<Operation>) {
        val old = effective(path = paths.before, operation = operations.before, side = context.baseline)
        val new = effective(path = paths.after, operation = operations.after, side = context.candidate)
        old.forEach { [key, parameter] ->
            val found = new[key]
            if (found == null) removed(name, parameter)
            found?.let { candidate -> common(name, Both(before = parameter, after = candidate)) }
        }
        new.forEach { [key, parameter] -> if (key !in old) added(name, parameter) }
    }

    private fun removed(name: String, parameter: Parameter) {
        context.report(
            rule = "parameter-removed",
            impacts = bothBreaking.takeIf { parameter.isRequired } ?: clientBreaking,
            message = "The parameter ${labelOf(parameter)} of $name is removed",
            before = parameter,
            after = null,
        )
    }

    private fun added(name: String, parameter: Parameter) {
        val rule = "parameter-required-added".takeIf { parameter.isRequired } ?: "parameter-added"
        val impacts = clientBreaking.takeIf { parameter.isRequired } ?: neitherBreaking
        val required = " required".takeIf { parameter.isRequired }.orEmpty()
        context.report(
            rule = rule,
            impacts = impacts,
            message = "The$required parameter ${labelOf(parameter)} is added to $name",
            before = null,
            after = parameter,
        )
    }

    private fun common(name: String, parameters: Both<Parameter>) {
        val before = parameters.before
        val after = parameters.after
        val label = "The parameter ${labelOf(after)} of $name"
        val isReshaped = Serialization.of(before) != Serialization.of(after)
        if (after.isRequired && !before.isRequired) {
            val message = "$label is required"
            report(parameters = parameters, rule = "parameter-required", impacts = clientBreaking, message = message)
        }
        if (before.isRequired && !after.isRequired) {
            val message = "$label is optional"
            report(parameters = parameters, rule = "parameter-optional", impacts = providerBreaking, message = message)
        }
        if (isReshaped) {
            val message = "$label is serialized differently"
            report(parameters = parameters, rule = "parameter-serialization", impacts = bothBreaking, message = message)
        }
        if (after.isDeprecated && !before.isDeprecated) {
            val message = "$label is deprecated"
            report(parameters = parameters, rule = "parameter-deprecated", impacts = informing, message = message)
        }
        emptiness(label = label, parameters = parameters)
        val old = context.baseline.contentOf(before)
        val new = context.candidate.contentOf(after)
        context.schemas(before = old.schema, after = new.schema, direction = Direction.Request)
        context.schemas(before = old.itemSchema, after = new.itemSchema, direction = Direction.Request)
    }

    private fun emptiness(label: String, parameters: Both<Parameter>) {
        val isAllowed = parameters.after.isEmptyValueAllowed
        if (parameters.before.isEmptyValueAllowed == isAllowed) return
        val impacts = providerBreaking.takeIf { isAllowed } ?: clientBreaking
        val now = "now".takeIf { isAllowed } ?: "no longer"
        val message = "$label $now allows an empty value"
        report(parameters = parameters, rule = "parameter-empty-value", impacts = impacts, message = message)
    }

    private fun report(parameters: Both<Parameter>, rule: String, impacts: Pair<Impact, Impact>, message: String) {
        context.report(
            rule = rule,
            impacts = impacts,
            message = message,
            before = parameters.before,
            after = parameters.after,
        )
    }

    private fun effective(path: Path, operation: Operation, side: Side): Map<String, Parameter> {
        val count = path.item.parameters.size + operation.parameters.size
        context.spend(STEPS_PER_PARAMETER * count)
        val shared = path.item.parameters.mapNotNull { parameter -> side.resolve(parameter) }
        val own = operation.parameters.mapNotNull { parameter -> side.resolve(parameter) }
        return (shared + own).associateKeyed { parameter -> keyOf(path.positions, parameter) to parameter }
    }

    private fun keyOf(positions: Map<String, Int>, parameter: Parameter): String {
        val placement = parameter.placement
        if (placement == ParameterPlacement.Path) {
            return placement.keyword + SEPARATOR + (positions[parameter.name] ?: UNPLACED)
        }
        val name = parameter.name.lowercase().takeIf { placement == ParameterPlacement.Header } ?: parameter.name
        return placement.keyword + SEPARATOR + name
    }

    private fun labelOf(parameter: Parameter): String = "${shown(parameter.name)} in ${parameter.placement.keyword}"
}
