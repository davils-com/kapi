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

import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathTemplate
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class PathParameters(
    private val scope: RuleScope,
    private val template: PathTemplate,
    shared: Set<String>,
) {
    private val names: Set<String> = OrderedSet(template.parameters)

    private val undeclared: List<String> = names.filterNot(shared::contains)

    private val unused: List<String> = shared.filterNot(names::contains)

    fun check(operation: Operation, own: Set<String>) {
        scope.budget.spend(1L + undeclared.size + unused.size)
        undeclared.filterNot(own::contains).forEach { name ->
            val message = "The path $template names the parameter $name, which the operation does not declare"
            scope.report(DiagnosticCodes.PATH_PARAMETER_UNDECLARED, message, operation)
        }
        val needless = OrderedSet(unused + own.filterNot(names::contains))
        needless.forEach { name ->
            val message = "The operation declares the path parameter $name, which the path $template does not name"
            scope.report(DiagnosticCodes.PATH_PARAMETER_UNUSED, message, operation)
        }
    }
}
