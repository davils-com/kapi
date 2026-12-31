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

package com.davils.kapi.spec.openapi.export

import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement

/**
 * A schema written as JSON Schema 2020-12 by [SchemaExport].
 *
 * @property content the schema, whose references lead to `#/$defs/` and a name of [definitions].
 * @property definitions the names of every definition the schema leads to, directly or through another, sorted.
 * @property refusals what could not be written faithfully, here or in one of the [definitions]; the schema must not be
 * used unless this is empty.
 * @since 2.3.0
 */
@DavilsInternal
public class ExportedSchema internal constructor(
    public val content: JsonElement,
    public val definitions: List<String>,
    public val refusals: List<ExportRefusal>,
) {
    override fun toString(): String = "ExportedSchema(${definitions.size} definitions)"
}
