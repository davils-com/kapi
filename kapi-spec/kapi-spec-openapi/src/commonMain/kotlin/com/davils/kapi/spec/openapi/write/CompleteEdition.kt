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

internal object CompleteEdition : Edition {
    override val isComplete: Boolean = true

    override fun textOf(reference: Reference): String = reference.text

    override fun schemeOf(requirement: SecurityRequirement, key: String): String = key

    override fun targetOf(schema: SchemaDefinition, text: String): String = text

    override fun dynamicOf(schema: SchemaDefinition, text: String): String = text

    override fun linkOf(url: String): String = url
}
