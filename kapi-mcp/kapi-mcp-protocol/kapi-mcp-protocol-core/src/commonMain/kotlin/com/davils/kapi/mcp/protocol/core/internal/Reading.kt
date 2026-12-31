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

package com.davils.kapi.mcp.protocol.core.internal

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

@OptIn(DavilsInternal::class)
internal object Reading {
    val EMPTY: JsonObject = JsonObject(emptyMap())

    fun <T> of(read: () -> T): Outcome<T, String> = isolated(read).fold(
        onSuccess = { value -> Outcome.Success(value) },
        onFailure = { failure -> Outcome.Failure(SafeText.text(failure.message.orEmpty())) },
    )

    fun objectOf(value: JsonElement?, name: String): JsonObject =
        requireNotNull(value as? JsonObject) { "$name must be an object" }

    fun textIn(members: JsonObject, name: String): String =
        requireNotNull(textOrNull(members, name)) { "$name must be a string" }

    fun textOrNull(members: JsonObject, name: String): String? = members[name]?.textOrNull()

    fun objectIn(members: JsonObject, name: String): JsonObject = objectOf(members[name], name)

    fun metadataIn(members: JsonObject): JsonObject = members[Members.META] as? JsonObject ?: EMPTY

    fun countIn(members: JsonObject, name: String): Long? {
        val count = (members[name] as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.longOrNull
        return count?.takeIf { value -> value >= 0 }
    }

    fun flagIn(members: JsonObject, name: String): Boolean? {
        val value = (members[name] as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)
        return value?.booleanOrNull
    }
}
