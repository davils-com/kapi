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
import com.davils.kapi.spec.openapi.PathItems
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

internal object PathTargets {
    fun resolved(item: PathItem, side: Side): PathItem? {
        val chain = PathItems.chain(side.document, item)
        val unresolved = chain.last().reference.takeUnless { PathItems.isCyclic(side.document, chain) }
        val isTooLong = side.isTooLong(chain.size - 1)
        unresolved?.let { reference -> side.missing(reference.text) }
        return side.document.resolve(item).takeIf { unresolved == null && !isTooLong }
    }

    fun operationsOf(item: PathItem): Map<String, Operation> {
        val fixed = item.operations.entries.map { [method, operation] -> method.keyword.uppercase() to operation }
        val additional = item.additionalOperations.entries.map { [method, operation] -> method to operation }
        return (fixed + additional).associateKeyed { pair -> pair }
    }
}
