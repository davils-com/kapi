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

package com.davils.kapi.mcp.operation.schema

import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.operation.internal.CompiledSchemas
import com.davils.kapi.spec.schema.JsonSchema
import com.davils.kapi.spec.schema.SchemaLimitsBuilder

/**
 * Returns the compiler of JSON Schema 2020-12 a catalog checks arguments and results with.
 *
 * A schema that refers to another document is refused, and nothing is ever loaded. Every check is bounded, so neither a
 * hostile schema nor a hostile value runs long.
 *
 * ```kotlin
 * val catalog = catalog(jsonSchemas())
 * ```
 *
 * @param isFormatAsserted whether a `format` such as `date-time` is checked instead of being a note.
 * @param limits the limits of a schema and a check.
 * @return the compiler, which is immutable and safe to share between threads.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit lies outside its bounds.
 * @since 2.3.0
 */
public fun jsonSchemas(
    isFormatAsserted: Boolean = false,
    limits: SchemaLimitsBuilder.() -> Unit = {},
): SchemaCompiler {
    val compiler = JsonSchema.compiler {
        this.isFormatAsserted = isFormatAsserted
        limits(limits)
    }
    return CompiledSchemas(compiler)
}
