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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceDefinition
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.withIndex

@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<CatalogState>.updatesOf(find: (CatalogState) -> Bound<ResourceDefinition, Resource>?): Flow<Unit> {
    val found = transformWhile { state ->
        emit(find(state))
        !state.isClosed
    }
    val places = found.distinctUntilChanged().withIndex()
    val updates = places.transformLatest { [index, resource] ->
        if (resource != null && index > 0) emit(Unit)
        resource?.item?.updates?.let { source -> val _ = attempted { emitAll(source) } }
    }
    return updates.conflate()
}
