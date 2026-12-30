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

package com.davils.kapi.mcp.core.fixture

import com.davils.kapi.mcp.core.call.ArgumentProblem
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

val requiringSchemas: SchemaCompiler = SchemaCompiler { schema ->
    val required = (schema["required"] as? JsonArray).orEmpty().map { name -> (name as JsonPrimitive).content }
    Outcome.Success(
        SchemaCheck { value ->
            val missing = required.filterNot(value::containsKey)
            missing.map { name -> ArgumentProblem(pointer = "/$name", message = "is required") }
        },
    )
}

fun objectSchema(vararg required: String): JsonObject = JsonObject(
    mapOf("type" to JsonPrimitive("object"), "required" to JsonArray(required.map(::JsonPrimitive))),
)

fun arguments(vararg members: Pair<String, String>): JsonObject =
    JsonObject(members.associate { [name, value] -> name to JsonPrimitive(value) })
