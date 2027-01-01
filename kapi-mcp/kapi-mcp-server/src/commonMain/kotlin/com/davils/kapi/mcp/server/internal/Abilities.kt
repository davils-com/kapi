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

import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.protocol.core.ExtensionNames
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject

private const val ELICITATION: String = "elicitation"

private const val EXTENSIONS: String = "extensions"

internal object Abilities {
    private val EMPTY: JsonObject = JsonObject(emptyMap())

    private val modes: Map<String, InputKind> = mapOf("form" to InputKind.Form, "url" to InputKind.Link)

    private val others: Map<String, InputKind> = mapOf("sampling" to InputKind.Sampling, "roots" to InputKind.Roots)

    private val plain: Set<String> = setOf("form")

    val tasks: JsonObject = JsonObject(mapOf(ExtensionNames.TASKS to EMPTY))

    fun lackingFor(question: InputRequired, capabilities: JsonObject): JsonObject? {
        val lacking = question.requests.mapTo(mutableSetOf(), InputRequest::kind) - askableOf(capabilities)
        if (lacking.isEmpty()) return null
        val lackingModes = modes.filterValues(lacking::contains).mapValues { EMPTY }
        val lackingOthers = others.filterValues(lacking::contains).mapValues { EMPTY }
        val elicitation = mapOf(ELICITATION to JsonObject(lackingModes)).takeUnless { lackingModes.isEmpty() }
        return JsonObject(elicitation.orEmpty() + lackingOthers)
    }

    fun askableOf(capabilities: JsonObject): Set<InputKind> {
        val declared = others.filterKeys { name -> capabilities[name] is JsonObject }
        return modes.filterKeys(modesOf(capabilities)::contains).values.toSet() + declared.values
    }

    fun tasksLackingIn(capabilities: JsonObject): JsonObject? {
        val extensions = capabilities[EXTENSIONS] as? JsonObject
        val isKnown = extensions?.get(ExtensionNames.TASKS) is JsonObject
        return JsonObject(mapOf(EXTENSIONS to tasks)).takeUnless { isKnown }
    }

    fun refusalFor(lacking: JsonObject): ProtocolFailure = ProtocolFailure(
        code = ErrorCodes.MISSING_CAPABILITY,
        message = "The client lacks a capability the request needs",
        data = JsonObject(mapOf("requiredCapabilities" to lacking)),
    )

    private fun modesOf(capabilities: JsonObject): Set<String> {
        val declared = capabilities[ELICITATION] as? JsonObject ?: return emptySet()
        return declared.keys.ifEmpty { plain }
    }
}
