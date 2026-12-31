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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.pipeline.isTrue
import com.davils.kapi.codegen.core.pipeline.valueOrNull
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem

internal object OperationNames {
    fun nameOf(method: String, path: String, operation: Operation): String {
        val fallback = method.lowercase() + " " + path
        val declared = declaredName(operation) ?: fallback
        return Identifiers.member(declared)
    }

    fun declaredName(operation: Operation): String? {
        val named = operation.extensions.text(Keywords.NAME)
        return named.valueOrNull() ?: operation.operationId
    }

    fun methodsOf(item: PathItem): List<Pair<String, Operation>> {
        val standard = item.operations.entries.sortedBy { [method, _] -> method.ordinal }
        val named = standard.map { [method, operation] -> method.keyword.uppercase() to operation }
        val additional = item.additionalOperations.entries.sortedBy { [method, _] -> method }
        val all = named + additional.map { [method, operation] -> method to operation }
        return all.filterNot { [_, operation] -> operation.extensions.flag(Keywords.IGNORE).isTrue() }
    }
}
