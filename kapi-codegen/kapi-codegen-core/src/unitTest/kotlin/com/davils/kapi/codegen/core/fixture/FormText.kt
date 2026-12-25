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

package com.davils.kapi.codegen.core.fixture

import com.davils.kapi.runtime.core.negotiation.MediaType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val LINE: String = "\r\n"

internal object FormText {
    fun of(content: JsonObject, mediaType: MediaType): String {
        val fields = content.flatMap { [name, value] -> valuesOf(value).map { text -> name to text } }
        val query = fields.joinToString("&") { [name, text] -> "$name=$text" }
        return mediaType.parameter("boundary")?.let { boundary -> parts(fields, "--$boundary") } ?: query
    }

    private fun valuesOf(value: JsonElement): List<String> {
        val items = value as? JsonArray ?: listOf(value)
        return items.map { item -> item.jsonPrimitive.content }
    }

    private fun parts(fields: List<Pair<String, String>>, delimiter: String): String {
        val parts = fields.flatMap { [name, text] ->
            listOf(delimiter, """Content-Disposition: form-data; name="$name"""", "", text)
        }
        return (parts + "$delimiter--").joinToString(separator = LINE, postfix = LINE)
    }
}
