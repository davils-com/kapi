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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.question.AnswerSettings
import com.davils.kapi.mcp.protocol.core.ExtensionNames
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject

private const val FORM: String = "form"

private const val URL: String = "url"

internal object Abilities {
    private val EMPTY: JsonObject = JsonObject(emptyMap())

    private val tasks: Map<String, JsonObject> =
        mapOf("extensions" to JsonObject(mapOf(ExtensionNames.TASKS to EMPTY)))

    fun stateless(settings: ConnectionSettings): JsonObject {
        val passed = setOf(FORM, URL).takeIf { settings.answers.isPassingOn }
        return JsonObject(of(settings.answers, passed.orEmpty()) + tasks.takeIf { settings.tasks.isEnabled }.orEmpty())
    }

    fun handshake(settings: ConnectionSettings): JsonObject = JsonObject(of(settings.answers, emptySet()))

    private fun of(answers: AnswerSettings, passed: Set<String>): Map<String, JsonObject> {
        val modes = passed + listOfNotNull(FORM.takeIf { answers.forms != null }, URL.takeIf { answers.links != null })
        val abilities = mapOf(
            "elicitation" to JsonObject(modes.associateWith { EMPTY }).takeIf { modes.isNotEmpty() },
            "sampling" to EMPTY.takeIf { answers.sampling != null },
            "roots" to EMPTY.takeIf { answers.roots != null },
        )
        return buildMap { abilities.forEach { [name, ability] -> ability?.let { found -> put(name, found) } } }
    }
}
