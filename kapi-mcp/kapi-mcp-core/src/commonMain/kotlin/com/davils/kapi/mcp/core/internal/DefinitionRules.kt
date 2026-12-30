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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.ContributionViolationCodes
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.maxLength
import com.davils.kore.core.validation.notBlank
import com.davils.kore.core.validation.violation.ViolationCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.reflect.KProperty

private const val NAME_MARKS: String = "_-."

private const val NAME_MESSAGE: String =
    "must hold 1 to ${ContributionLimits.MAX_NAME_LENGTH} letters, digits, underscores, hyphens and dots of ASCII"

private const val SIZE_MESSAGE: String =
    "must hold at most ${ContributionLimits.MAX_NODES} values and nest at most ${ContributionLimits.MAX_DEPTH} deep"

private const val OBJECT_MESSAGE: String = """must describe an object with "type": "object" at its root"""

private const val URI_MESSAGE: String =
    "must hold 1 to ${ContributionLimits.MAX_URI_LENGTH} characters without white space or control characters"

private const val ICONS_MESSAGE: String = "must hold at most ${ContributionLimits.MAX_ICONS} icons"

internal object DefinitionRules {
    fun isName(text: String): Boolean = text.length in 1..ContributionLimits.MAX_NAME_LENGTH && text.all(::isNamePart)

    fun isUri(text: String): Boolean =
        text.length in 1..ContributionLimits.MAX_URI_LENGTH && text.none { char -> char <= ' ' || char == '\u007F' }

    fun ValidationScope.hasName(property: KProperty<*>, name: String) {
        if (!isName(name)) fail(property, NAME_MESSAGE, ContributionViolationCodes.INVALID_NAME)
    }

    fun ValidationScope.hasUri(property: KProperty<*>, uri: String) {
        if (!isUri(uri)) fail(property, URI_MESSAGE, ContributionViolationCodes.INVALID_URI)
    }

    fun ValidationScope.hasText(property: KProperty<*>, text: String, maximum: Int) {
        val isPresent = notBlank(property, text)
        if (isPresent) maxLength(property = property, value = text, maximum = maximum)
    }

    fun ValidationScope.hasSchema(property: KProperty<*>, schema: JsonObject) {
        val type = schema["type"] as? JsonPrimitive
        val isObject = type != null && type.isString && type.content == "object"
        if (!isObject) fail(property, OBJECT_MESSAGE, ContributionViolationCodes.INVALID_SCHEMA)
        hasSize(property = property, value = schema, code = ContributionViolationCodes.INVALID_SCHEMA)
    }

    fun ValidationScope.hasSize(
        property: KProperty<*>,
        value: JsonElement,
        code: ViolationCode = ViolationCode.TOO_LONG,
    ) {
        if (!JsonSize.isWithinLimits(value)) fail(property, SIZE_MESSAGE, code)
    }

    fun ValidationScope.hasIcons(property: KProperty<*>, icons: List<Icon>) {
        if (icons.size > ContributionLimits.MAX_ICONS) fail(property, ICONS_MESSAGE, ViolationCode.TOO_MANY)
    }

    private fun isNamePart(char: Char): Boolean =
        char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in NAME_MARKS
}
