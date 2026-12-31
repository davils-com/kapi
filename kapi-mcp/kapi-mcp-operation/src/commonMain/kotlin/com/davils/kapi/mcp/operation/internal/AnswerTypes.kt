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

package com.davils.kapi.mcp.operation.internal

import com.davils.kapi.runtime.core.negotiation.MediaType

private const val JSON: String = "json"

private const val TEXT: String = "text"

private val readable: Set<String> = setOf(JSON, "xml", "yaml", "javascript", "x-www-form-urlencoded")

internal object AnswerTypes {
    fun isJson(type: MediaType?): Boolean = type != null && suffixOf(type) == JSON

    fun isBinary(type: MediaType?): Boolean = type != null && type.type != TEXT && suffixOf(type) !in readable

    private fun suffixOf(type: MediaType): String {
        val subtype = type.subtype.lowercase()
        return subtype.substringAfterLast('+')
    }
}
