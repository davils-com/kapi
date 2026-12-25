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

package com.davils.kapi.runtime.testing.contract.internal

import com.davils.kapi.spec.core.value.NumberValue
import com.davils.kore.core.failure.isolated
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val words: Set<String> = setOf("null", "true", "false")

internal object JsonText {
    fun textOf(body: ByteString): String? {
        val bytes = body.toByteArray()
        return isolated { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
    }

    fun parse(text: String): JsonElement? {
        val element = isolated { Json.parseToJsonElement(text) }.getOrNull()
        return element?.takeIf(::isStrict)
    }

    private fun isStrict(root: JsonElement): Boolean {
        val pending = ArrayDeque(listOf(root))
        var isValid = true
        while (isValid && pending.isNotEmpty()) {
            val element = pending.removeLast()
            isValid = (element as? JsonPrimitive)?.let(::isLiteral) != false
            pending += childrenOf(element)
        }
        return isValid
    }

    private fun isLiteral(primitive: JsonPrimitive): Boolean {
        val content = primitive.content
        return primitive.isString || content in words || NumberValue.parseOrNull(content) != null
    }

    private fun childrenOf(element: JsonElement): Collection<JsonElement> = when (element) {
        is JsonPrimitive -> emptyList()
        is JsonArray -> element
        is JsonObject -> element.values
    }
}
