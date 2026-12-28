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

package com.davils.kapi.spec.openapi.bundle

import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.path.PathItemBuilder
import com.davils.kapi.spec.openapi.read.shape.Keys

internal data class PlacedOperation(val place: List<String>, val operation: Operation, val alone: PathItem) {
    companion object {
        fun of(item: PathItem): List<PlacedOperation> {
            val standard = item.operations.map { [method, operation] ->
                val builder = PathItemBuilder()
                builder.operations[method] = operation
                PlacedOperation(place = listOf(method.keyword), operation = operation, alone = builder.build())
            }
            val additional = item.additionalOperations.map { [method, operation] ->
                val builder = PathItemBuilder()
                builder.additionalOperations[method] = operation
                val place = listOf(Keys.ADDITIONAL_OPERATIONS, method)
                PlacedOperation(place = place, operation = operation, alone = builder.build())
            }
            return standard + additional
        }
    }
}
