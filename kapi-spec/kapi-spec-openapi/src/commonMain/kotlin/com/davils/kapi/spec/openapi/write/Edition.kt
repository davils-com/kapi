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

package com.davils.kapi.spec.openapi.write

import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.security.SecurityRequirement

internal interface Edition {
    val isComplete: Boolean

    fun textOf(reference: Reference): String

    fun schemeOf(requirement: SecurityRequirement, key: String): String

    fun targetOf(schema: SchemaDefinition, text: String): String

    fun dynamicOf(schema: SchemaDefinition, text: String): String

    fun linkOf(url: String): String?
}
