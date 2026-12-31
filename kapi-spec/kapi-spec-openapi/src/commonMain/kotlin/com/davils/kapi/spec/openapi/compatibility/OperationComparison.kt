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

import com.davils.kapi.spec.core.value.ExtensionName
import com.davils.kapi.spec.core.value.ExtensionReading
import com.davils.kapi.spec.openapi.model.path.Callback
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import com.davils.kore.core.concurrency.Criticality

private val criticalityKeyword: ExtensionName = ExtensionName("x-kapi-criticality")

private const val UNDECLARED: String = "undeclared"

internal class OperationComparison(
    private val context: Context,
    private val calls: ArrayDeque<Call>,
    private val depth: Int,
) {
    private val servers: ServerComparison = ServerComparison(context)

    private val parameters: ParameterComparison = ParameterComparison(context)

    private val contents: ContentComparison = ContentComparison(context)

    fun removed(name: String, operation: Operation) {
        context.report(
            rule = "operation-removed",
            impacts = clientBreaking,
            message = "The operation $name is removed",
            before = operation,
            after = null,
        )
    }

    fun added(name: String, operation: Operation) {
        context.report(
            rule = "operation-added",
            impacts = providerBreaking,
            message = "The operation $name is added",
            before = null,
            after = operation,
        )
    }

    fun compare(name: String, paths: Both<Path>, operations: Both<Operation>) {
        context.spend(1)
        deprecated(name, operations)
        identity(name, operations)
        criticality(name, operations)
        ToolComparison.compare(context = context, name = name, operations = operations)
        servers.operation(name = name, paths = paths, operations = operations)
        parameters.compare(name = name, paths = paths, operations = operations)
        contents.request(name, operations)
        contents.responses(name, operations)
        SecurityComparison.requirements(context = context, name = name, operations = operations)
        callbacks(name, operations)
    }

    private fun callbacks(name: String, operations: Both<Operation>) {
        val old = operations.before.callbacks
        val new = operations.after.callbacks
        val names = OrderedSet(old.keys + new.keys)
        context.spend(names.size)
        names.forEach { callback ->
            val before = old[callback]
            val after = new[callback]
            val items = Both(
                before = before?.let { found -> context.baseline.resolve<Callback>(found) }?.expressions.orEmpty(),
                after = after?.let { found -> context.candidate.resolve<Callback>(found) }?.expressions.orEmpty(),
            )
            calls += Call(
                context = context,
                kind = Call.Kind.Callback,
                name = " as ${shown(callback)} of $name",
                items = items,
                depth = depth + 1,
            )
        }
    }

    private fun deprecated(name: String, operations: Both<Operation>) {
        val isNew = operations.after.isDeprecated && !operations.before.isDeprecated
        if (!isNew) return
        context.report(
            rule = "operation-deprecated",
            impacts = informing,
            message = "The operation $name is deprecated",
            before = operations.before,
            after = operations.after,
        )
    }

    private fun identity(name: String, operations: Both<Operation>) {
        val before = operations.before.operationId
        val after = operations.after.operationId
        if (before == null || after == null || before == after) return
        context.report(
            rule = "operation-id-changed",
            impacts = bothBreaking,
            message = "The operation id of $name changes from ${shown(before)} to ${shown(after)}",
            before = operations.before,
            after = operations.after,
        )
    }

    private fun criticality(name: String, operations: Both<Operation>) {
        val before = criticalityOf(operations.before)
        val after = criticalityOf(operations.after)
        if (before == after) return
        val shown = listOf(before, after).joinToString(" to ") { criticality -> criticality?.token ?: UNDECLARED }
        context.report(
            rule = "operation-criticality",
            impacts = informing,
            message = "The criticality of $name changes from $shown",
            before = operations.before,
            after = operations.after,
        )
    }

    private fun criticalityOf(operation: Operation): Criticality? {
        val reading = operation.extensions.text(criticalityKeyword)
        val text = (reading as? ExtensionReading.Present<String>)?.value
        return text?.let(Criticality::parseOrNull)
    }
}
