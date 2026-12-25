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

import com.davils.kapi.spec.core.value.ExtensionName
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.PathItems
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal object PathItemRules {
    fun check(scope: RuleScope) {
        val items = scope.all<PathItem>()
        val referring = items.filter { item -> item.reference != null }
        referring.forEach { item -> reference(scope, item) }
    }

    private fun reference(scope: RuleScope, item: PathItem) {
        val chain = scope.chainOf(item)
        if (PathItems.isCyclic(scope.document, chain)) {
            val message = "The reference of the path item leads back to itself"
            return scope.report(DiagnosticCodes.REFERENCE_CYCLE, message, item)
        }
        if (chain.size - 1 > scope.limits.maximumReferenceHops) {
            val message = "The reference of the path item passes through more references than a reading follows"
            return scope.report(DiagnosticCodes.REFERENCE_CHAIN_TOO_LONG, message, item)
        }
        chain.getOrNull(1)?.let { target -> conflicts(scope, item, scope.resolve(target)) }
    }

    private fun conflicts(scope: RuleScope, item: PathItem, target: PathItem) {
        val declared = OrderedSet(fieldsOf(scope, target))
        val repeated = fieldsOf(scope, item).filter { field -> field in declared }
        repeated.forEach { field ->
            val message = "The path item declares $field both beside its reference and in the target of it; what " +
                "stands beside the reference applies"
            scope.report(DiagnosticCodes.PATH_REFERENCE_CONFLICT, message, item)
        }
    }

    private fun fieldsOf(scope: RuleScope, item: PathItem): List<String> {
        val parameters = item.parameters.mapNotNull { parameter -> scope.document.resolve(parameter) }
        val extensions = item.extensions.entries.keys
        val fields = buildList {
            addAll(item.operations.keys.map { method -> "the operation ${method.keyword}" })
            addAll(item.additionalOperations.keys.map { method -> "the operation $method" })
            addAll(parameters.map { parameter -> "the parameter ${parameter.name} in ${parameter.placement.keyword}" })
            addAll(listOf("servers").filter { item.servers.isNotEmpty() })
            addAll(extensions.map(ExtensionName::value))
        }
        fields.forEach { field -> scope.budget.spendText(field.length) }
        return fields
    }
}
