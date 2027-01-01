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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.Root
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

private const val ROOTS: String = "roots"

/**
 * Writes and reads which folders a client works in.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object RootsJson {
    /**
     * Writes the folders.
     *
     * @param answer the folders.
     * @return the result of `roots/list`.
     * @since 2.3.0
     */
    public fun answer(answer: InputAnswer.Roots): JsonObject =
        JsonObject(mapOf(ROOTS to JsonArray(answer.folders.map(::written))))

    /**
     * Reads the folders.
     *
     * @param value the result of `roots/list`, which may come from an attacker.
     * @return the folders, or `null` if [value] holds something else.
     * @since 2.3.0
     */
    public fun answerOrNull(value: JsonElement): InputAnswer.Roots? {
        val read = Reading.of {
            val roots = Reading.objectOf(value, ROOTS)[ROOTS] as? JsonArray
            InputAnswer.Roots(requireNotNull(roots) { "$ROOTS must be a list" }.map(::rootOf))
        }
        return (read as? Outcome.Success)?.value
    }

    private fun written(root: Root): JsonObject = buildJsonObject {
        text(name = Members.URI, value = root.uri)
        text(name = Members.NAME, value = root.name)
    }

    private fun rootOf(value: JsonElement): Root {
        val members = Reading.objectOf(value, ROOTS)
        return Root(uri = Reading.textIn(members, Members.URI), name = Reading.textOrNull(members, Members.NAME))
    }
}
