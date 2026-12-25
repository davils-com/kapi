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

package com.davils.kapi.runtime.testing.contract.internal

import com.davils.kapi.runtime.testing.contract.ExchangeSide
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

internal class AccessRules(private val parts: SchemaParts, private val side: ExchangeSide) {
    fun optional(schema: SchemaDefinition): Set<String> {
        val properties = parts.possible(schema).flatMap { part -> part.properties.entries }
        val hidden = properties.filter { [_, property] -> isHidden(property) }
        return hidden.mapTo(HashSet()) { [name, _] -> name }
    }

    private fun isHidden(property: Schema): Boolean = parts.always(property).any { part ->
        when (side) {
            ExchangeSide.Request -> part.isReadOnly
            ExchangeSide.Response -> part.isWriteOnly
        }
    }
}
