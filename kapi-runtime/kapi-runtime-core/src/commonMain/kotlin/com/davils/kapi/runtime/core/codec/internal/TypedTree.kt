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

@file:OptIn(ExperimentalSerializationApi::class)

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.codec.Decoding
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

private const val NOT_AN_INTEGER: String = "The content holds no integer in the range of its type where it needs one"

private const val NOT_A_NUMBER: String = "The content holds no number where it needs one"

private const val NOT_A_FLAG: String = "The content holds neither true nor false where it needs one of them"

private const val NEVER_NULL: String = "The content holds null where it needs a value or nothing"

private val flags: Set<String> = setOf("true", "false")

internal class TypedTree(
    private val maxFreeFormDepth: Int,
    private val dialect: JsonDialect,
    private val isText: Boolean,
    private val maxDepth: Int = typedDepth,
) {
    private val path = TreePath()

    private var failure: String? = null

    fun fitted(descriptor: SerialDescriptor, element: JsonElement): Decoding<JsonElement> {
        val fitted = fit(ValueKind.of(descriptor), element)
        val failed = failure?.let { reason -> Decoding.Failed(reason) }
        return failed ?: Decoding.Decoded(fitted)
    }

    private fun fit(kind: ValueKind, element: JsonElement): JsonElement {
        if (kind == ValueKind.FreeForm) return freeForm(element)
        val structure = kind as? ValueKind.Structure
        return when (element) {
            is JsonNull -> element
            is JsonPrimitive -> primitive(kind, element)
            is JsonArray -> nested(element) { items(structure, element) }
            is JsonObject -> nested(element) { members(structure, element) }
        }
    }

    private inline fun nested(element: JsonElement, fit: () -> JsonElement): JsonElement {
        if (path.depth < maxDepth) return fit()
        fail("A typed value of the content nests deeper than $maxDepth levels")
        return element
    }

    private fun freeForm(element: JsonElement): JsonElement {
        if (!isWithin(element, maxFreeFormDepth)) {
            fail("A free-form value of the content nests deeper than $maxFreeFormDepth levels")
        }
        return element
    }

    private fun isWithin(element: JsonElement, depth: Int): Boolean = when (element) {
        is JsonPrimitive -> true
        is JsonArray -> depth > 0 && element.all { item -> isWithin(item, depth - 1) }
        is JsonObject -> depth > 0 && element.values.all { item -> isWithin(item, depth - 1) }
    }

    private fun items(structure: ValueKind.Structure?, array: JsonArray): JsonElement {
        val item = structure?.item() ?: ValueKind.Other
        val fitted = array.mapIndexed { index, element -> path.within(index) { fit(item, element) } }
        val isSame = array.indices.all { index -> fitted[index] === array[index] }
        return array.takeIf { isSame } ?: JsonArray(fitted)
    }

    private fun members(structure: ValueKind.Structure?, json: JsonObject): JsonElement {
        val fitted = Members<String, JsonElement>()
        var isSame = true
        json.forEach { [name, element] ->
            val changed = path.within(name) { member(structure, name, element) }
            isSame = isSame && changed === element
            fitted.add(name, changed)
        }
        return json.takeIf { isSame } ?: JsonObject(fitted.build())
    }

    private fun member(structure: ValueKind.Structure?, name: String, element: JsonElement): JsonElement {
        if (element is JsonNull && structure?.isNullRefused(name) == true) fail(NEVER_NULL)
        return fit(structure?.member(name) ?: ValueKind.Other, element)
    }

    private fun primitive(kind: ValueKind, primitive: JsonPrimitive): JsonElement = when (kind) {
        is ValueKind.Integer -> integer(kind, primitive)
        ValueKind.Real -> real(primitive)
        ValueKind.Flag -> flag(primitive)
        ValueKind.FreeForm, ValueKind.Other, is ValueKind.Structure -> guarded(primitive)
    }

    private fun integer(kind: ValueKind.Integer, primitive: JsonPrimitive): JsonElement {
        val number = numberOf(primitive)
        val whole = number?.let(JsonNumbers::integerOrNull)
        val isInRange = whole?.let(kind.parse) != null
        if (!isInRange) fail(NOT_AN_INTEGER)
        val isPlain = !primitive.isString && whole == primitive.content
        return primitive.takeIf { isPlain || !isInRange } ?: JsonUnquotedLiteral(whole)
    }

    private fun real(primitive: JsonPrimitive): JsonElement {
        val number = numberOf(primitive) ?: primitive.content.takeIf { dialect.isSpecialAllowed }
        if (number == null) fail(NOT_A_NUMBER)
        return JsonUnquotedLiteral(number).takeIf { primitive.isString && number != null } ?: primitive
    }

    private fun flag(primitive: JsonPrimitive): JsonElement {
        val isFlag = primitive.content in flags && isReadable(primitive)
        if (!isFlag) fail(NOT_A_FLAG)
        return primitive
    }

    private fun guarded(primitive: JsonPrimitive): JsonElement {
        val isNumber = !primitive.isString && JsonNumbers.isNumber(primitive.content)
        val guarded = primitive.content.takeIf { isNumber }?.let(JsonNumbers::guarded)
        val isSame = guarded == null || guarded == primitive.content
        return primitive.takeIf { isSame } ?: JsonUnquotedLiteral(guarded)
    }

    private fun numberOf(primitive: JsonPrimitive): String? {
        val content = primitive.content
        val isNumber = JsonNumbers.isNumber(content) && JsonNumbers.isFinite(content)
        return content.takeIf { isNumber && isReadable(primitive) }
    }

    private fun isReadable(primitive: JsonPrimitive): Boolean = isText || dialect.isLenient || !primitive.isString

    private fun fail(reason: String) {
        failure = failure ?: path.located(reason)
    }
}
