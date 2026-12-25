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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.codec.Decoding
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

private const val QUOTE: Char = '"'

private const val COMMA: Char = ','

private const val COLON: Char = ':'

private const val OBJECT_END: Char = '}'

private const val ARRAY_END: Char = ']'

private const val WHITESPACE: String = " \t\n\r"

private const val DELIMITERS: String = """"{}[],:"""

private const val COMMENT: Char = '/'

private const val LINE_COMMENT: String = "//"

private const val BLOCK_COMMENT: String = "/*"

private const val BLOCK_END: String = "*/"

private const val NULL: String = "null"

private val flags: Map<String, JsonPrimitive> = mapOf("true" to JsonPrimitive(true), "false" to JsonPrimitive(false))

private val specials: Set<String> = setOf("NaN", "Infinity", "-Infinity")

internal class JsonReader(private val text: String, limits: TreeLimits, private val dialect: JsonDialect) {
    private val budget: TreeBudget = TreeBudget(limits)

    private val strings: JsonStrings = JsonStrings(text, budget)

    private var position: Int = 0

    fun read(): Decoding<JsonElement> {
        val element = value(depth = 0)
        skip()
        if (position < text.length) budget.fail("The JSON value is followed by more text")
        val failed = budget.failure?.let { reason -> Decoding.Failed(reason) }
        return failed ?: Decoding.Decoded(element)
    }

    private fun value(depth: Int): JsonElement {
        skip()
        budget.node()
        val char = text.getOrNull(position)
        if (char == null) budget.fail(ENDS_EARLY)
        if (char == null || budget.isBroken) return JsonNull
        return when (JsonToken.of(char)) {
            JsonToken.Object -> members(depth + 1)
            JsonToken.Array -> items(depth + 1)
            JsonToken.Text -> JsonPrimitive(quoted())
            JsonToken.Literal -> literal(word())
        }
    }

    private fun members(depth: Int): JsonElement {
        budget.nesting(depth)
        position += 1
        val members = Members<String, JsonElement>()
        var isOpen = !isClosed(OBJECT_END)
        while (isOpen) {
            val name = name()
            separate()
            val isNew = members.add(name, value(depth))
            if (!isNew) budget.fail("An object of the content repeats a member")
            budget.members(members.size)
            isOpen = isContinued(OBJECT_END)
        }
        return JsonObject(members.build())
    }

    private fun items(depth: Int): JsonElement {
        budget.nesting(depth)
        position += 1
        val items = ArrayList<JsonElement>()
        var isOpen = !isClosed(ARRAY_END)
        while (isOpen) {
            items += value(depth)
            isOpen = isContinued(ARRAY_END)
        }
        return JsonArray(items)
    }

    private fun name(): String {
        skip()
        if (text.getOrNull(position) == QUOTE) return quoted()
        val word = word()
        val isName = dialect.isLenient && word.isNotEmpty()
        if (!isName) budget.fail("A member of an object has no quoted name")
        return word
    }

    private fun separate() {
        skip()
        if (text.getOrNull(position) != COLON) budget.fail("The name of a member is not followed by a colon")
        position += 1
    }

    private fun isContinued(end: Char): Boolean {
        if (isClosed(end)) return false
        val isSeparated = text.getOrNull(position) == COMMA
        if (!isSeparated) budget.fail("The parts of an array or an object are not separated by a comma")
        position += 1
        return isSeparated && !(dialect.isTrailingCommaAllowed && isClosed(end))
    }

    private fun isClosed(end: Char): Boolean {
        skip()
        val isEnd = text.getOrNull(position) == end
        if (isEnd) position += 1
        return isEnd || budget.isBroken
    }

    private fun quoted(): String {
        val [value, next] = strings.read(position + 1)
        position = next
        return value
    }

    private fun word(): String {
        val start = position
        while (position < text.length && !isDelimiter(text[position])) position += 1
        return text.substring(startIndex = start, endIndex = position)
    }

    private fun isDelimiter(char: Char): Boolean {
        val isComment = dialect.isCommentAllowed && char == COMMENT
        return isComment || char in DELIMITERS || char in WHITESPACE
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun literal(word: String): JsonElement {
        val isFree = dialect.isLenient && word.isNotEmpty()
        val isSpecial = dialect.isSpecialAllowed && word in specials
        val isNumber = JsonNumbers.isNumber(word)
        val flag = flags[word]
        val isLiteral = isNumber || isSpecial || isFree
        if (isNumber && !JsonNumbers.isFinite(word)) budget.fail("A number of the content is outside of a Double")
        if (word == NULL || flag != null) return flag ?: JsonNull
        if (!isLiteral) budget.fail("The content holds a word that is no JSON value")
        return JsonUnquotedLiteral(word).takeIf { isLiteral } ?: JsonNull
    }

    private fun skip() {
        var before = -1
        while (before != position) {
            before = position
            while (position < text.length && text[position] in WHITESPACE) position += 1
            if (dialect.isCommentAllowed) comment()
        }
    }

    private fun comment() {
        if (text.startsWith(LINE_COMMENT, position)) position = endOf(delimiter = "\n", isRequired = false)
        if (text.startsWith(BLOCK_COMMENT, position)) position = endOf(BLOCK_END, isRequired = true)
    }

    private fun endOf(delimiter: String, isRequired: Boolean): Int {
        val found = text.indexOf(delimiter, position + BLOCK_COMMENT.length)
        val isMissing = found < 0
        if (isMissing && isRequired) budget.fail(ENDS_EARLY)
        return text.length.takeIf { isMissing } ?: (found + delimiter.length)
    }

    companion object {
        const val ENDS_EARLY: String = "The JSON text ends early"
    }
}
