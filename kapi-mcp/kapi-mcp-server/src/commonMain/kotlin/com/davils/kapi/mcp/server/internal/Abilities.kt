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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.protocol.core.json.InputJson
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject

private const val ELICITATION: String = "elicitation"

internal object Abilities {
    private val EMPTY: JsonObject = JsonObject(emptyMap())

    private val plain: Set<String> = setOf("form")

    fun lackingFor(question: InputRequired, capabilities: JsonObject): JsonObject? {
        val lacking = question.requests.mapTo(mutableSetOf(), InputJson::modeOf) - modesOf(capabilities)
        if (lacking.isEmpty()) return null
        return JsonObject(mapOf(ELICITATION to JsonObject(lacking.associateWith { EMPTY })))
    }

    private fun modesOf(capabilities: JsonObject): Set<String> {
        val declared = capabilities[ELICITATION] as? JsonObject ?: return emptySet()
        return declared.keys.ifEmpty { plain }
    }
}
