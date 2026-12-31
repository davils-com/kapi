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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.compatibility.Impact
import com.davils.kapi.spec.openapi.model.path.Operation

internal object ToolComparison {
    fun compare(context: Context, name: String, operations: Both<Operation>) {
        val before = ToolView(operations.before)
        val after = ToolView(operations.after)
        val report = Report(context, name, operations)
        if (before.isOffered && !after.isOffered) report("tool-removed", clientBreaking, "is no tool any more")
        if (after.isOffered && !before.isOffered) report("tool-added", informing, "becomes a tool")
        if (before.isOffered && after.isOffered) changed(report, before, after)
    }

    private fun changed(report: Report, before: ToolView, after: ToolView) {
        val isRenamed = before.name != after.name && (before.hasName || after.hasName)
        if (isRenamed) {
            val names = "from ${shown(before.name)} to ${shown(after.name)}"
            report("tool-renamed", clientBreaking, "changes the name of its tool $names")
        }
        if (before.address != after.address) {
            report("tool-address-changed", clientBreaking, "changes whether it is a tool or a resource, or its uri")
        }
        arguments(report, before, after)
        if (before.effects != after.effects) {
            report("tool-effects-changed", informing, "changes the hints or the approval of its tool")
        }
    }

    private fun arguments(report: Report, before: ToolView, after: ToolView) {
        val old = before.fixed.keys + before.hidden
        val new = after.fixed.keys + after.hidden
        (new - old).forEach { argument ->
            report("tool-argument-hidden", clientBreaking, "takes the argument ${shown(argument)} from its tool")
        }
        (before.fixed.keys - new).forEach { argument ->
            report("tool-argument-opened", clientBreaking, "leaves the argument ${shown(argument)} to its tool")
        }
        (before.hidden - new - before.fixed.keys).forEach { argument ->
            report("tool-argument-opened", informing, "offers the argument ${shown(argument)} to its tool")
        }
        val kept = before.fixed.keys.intersect(after.fixed.keys)
        kept.filter { argument -> before.fixed[argument] != after.fixed[argument] }.forEach { argument ->
            report("tool-argument-changed", informing, "changes the fixed value of the argument ${shown(argument)}")
        }
    }

    private class Report(
        private val context: Context,
        private val name: String,
        private val operations: Both<Operation>,
    ) {
        operator fun invoke(rule: String, impacts: Pair<Impact, Impact>, change: String) {
            context.report(
                rule = rule,
                impacts = impacts,
                message = "The operation $name $change",
                before = operations.before,
                after = operations.after,
            )
        }
    }
}
