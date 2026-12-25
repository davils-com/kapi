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

package com.davils.kapi.codegen.core.emit

import com.davils.kapi.codegen.core.operation.plan.OperationPlan

internal object ParameterDocs {
    fun of(operation: OperationPlan): String? {
        val defaults = operation.parameters.mapNotNull { parameter ->
            parameter.default?.let { value -> "${parameter.name} = $value" }
        }
        val listed = defaults.joinToString(", ").ifEmpty { null } ?: return null
        return "A parameter that is left out is null here, where the document declares a default: $listed."
    }
}
