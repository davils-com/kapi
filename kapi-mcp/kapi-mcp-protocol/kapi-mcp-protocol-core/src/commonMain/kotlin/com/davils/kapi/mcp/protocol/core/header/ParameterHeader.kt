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

package com.davils.kapi.mcp.protocol.core.header

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * An argument of a tool that a request over HTTP repeats in a header field, so that whatever stands between client and
 * server can tell requests apart without reading their body. Immutable.
 *
 * @property name the name of the field.
 * @param path the names that lead to the argument.
 * @since 2.3.0
 */
@DavilsInternal
public class ParameterHeader(public val name: String, path: List<String>) {
    /**
     * The names that lead to the argument.
     *
     * @since 2.3.0
     */
    public val path: List<String> = path.immutableList()

    /**
     * Finds the argument.
     *
     * @param arguments the arguments of a call.
     * @return the argument as the field spells it, or `null` if it is missing, `null` or no single value.
     * @since 2.3.0
     */
    public fun valueIn(arguments: JsonObject): String? = foundIn(arguments)?.content

    /**
     * Tells whether a field says the same as the arguments.
     *
     * @param value the value of the field, or `null` if it is missing.
     * @param arguments the arguments of the call.
     * @return whether both have the same value or both have none.
     * @since 2.3.0
     */
    public fun matches(value: String?, arguments: JsonObject): Boolean {
        val argument = foundIn(arguments)
        val text = value?.let(HeaderText::decodeOrNull)
        val isDecoded = value == null || text != null
        return isDecoded && (text == argument?.content || isSameNumber(text, argument))
    }

    private fun foundIn(arguments: JsonObject): JsonPrimitive? {
        val found = path.fold<String, JsonElement?>(arguments) { value, name -> (value as? JsonObject)?.get(name) }
        return (found as? JsonPrimitive)?.takeUnless { value -> value is JsonNull }
    }

    private fun isSameNumber(text: String?, argument: JsonPrimitive?): Boolean {
        if (text == null || argument == null || argument.isString) return false
        val number = argument.content.toDoubleOrNull()
        val isLarge = text.toLongOrNull() != null && argument.content.toLongOrNull() != null
        return number != null && !isLarge && number == text.toDoubleOrNull()
    }

    override fun toString(): String = "ParameterHeader(${SafeText.text(name)})"
}
