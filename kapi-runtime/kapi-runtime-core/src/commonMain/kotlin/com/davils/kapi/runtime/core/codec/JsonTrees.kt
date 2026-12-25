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

package com.davils.kapi.runtime.core.codec

import com.davils.kapi.runtime.core.codec.internal.DefaultJson
import com.davils.kapi.runtime.core.codec.internal.JsonDialect
import com.davils.kapi.runtime.core.codec.internal.JsonNumbers
import com.davils.kapi.runtime.core.codec.internal.JsonReader
import com.davils.kapi.runtime.core.codec.internal.Members
import com.davils.kapi.runtime.core.codec.internal.TreeLimits
import com.davils.kapi.runtime.core.codec.internal.TypedTree
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

/**
 * Reads JSON text and maps JSON data to values the way every codec of kapi does.
 *
 * Internal to kapi: the codecs and the readers of parameters share it, so a value is checked the same way wherever it
 * comes from. A number or a flag is checked against the type that reads it: an integer must lie in the range of its
 * type, may have a fraction of zeros such as `5.0` and never wraps around, and a text is no number and no flag.
 *
 * @since 2.1.0
 */
@DavilsInternal
public object JsonTrees {
    /**
     * Reads [text] as JSON of RFC 8259 within the limits of [codecs].
     *
     * Its words, numbers and escapes must be those of RFC 8259 unless the JSON configuration of [codecs] allows more. A
     * control character that a string holds unescaped is read as it is, which RFC 8259 §9 leaves to a parser.
     *
     * @param codecs the codecs whose JSON and limits apply.
     * @param text the text, which may come from an attacker.
     * @return the data, or why [text] is no JSON or breaks a limit.
     * @since 2.1.0
     */
    public fun read(codecs: Codecs, text: String): Decoding<JsonElement> {
        val limits = TreeLimits(
            maxDepth = codecs.maxDepth,
            maxNodes = codecs.maxNodes,
            maxMembers = codecs.maxMembers,
        )
        return parsed(json = codecs.json, text = text, limits = limits)
    }

    /**
     * Maps [element] to a value.
     *
     * @param T the type of the value.
     * @param json the JSON configuration.
     * @param deserializer the deserializer of the value.
     * @param element the data, which may come from an attacker.
     * @param maxDepth the deepest nesting of the content; a free-form value may take seven eighths of it, so that it
     * can be written as a part of other content and read again.
     * @return the value, or why [element] holds none.
     * @since 2.1.0
     */
    public fun <T> decode(
        json: Json,
        deserializer: DeserializationStrategy<T>,
        element: JsonElement,
        maxDepth: Int,
    ): Decoding<T> {
        val limits = TreeLimits(maxDepth = maxDepth, maxNodes = Int.MAX_VALUE, maxMembers = Int.MAX_VALUE)
        val tree = TypedTree(limits.maxFreeFormDepth, JsonDialect(json.configuration), isText = false)
        return mapped(json = json, deserializer = deserializer, element = element, tree = tree)
    }

    /**
     * Maps [element], whose numbers and flags are written as texts, to a value, such as the fields of a form.
     *
     * @param T the type of the value.
     * @param json the JSON configuration.
     * @param deserializer the deserializer of the value.
     * @param element the data, which may come from an attacker.
     * @return the value, or why [element] holds none.
     * @since 2.1.0
     */
    public fun <T> decodeTexts(
        json: Json,
        deserializer: DeserializationStrategy<T>,
        element: JsonElement,
    ): Decoding<T> {
        val tree = TypedTree(Codecs.HARD_DEPTH, JsonDialect(json.configuration), isText = true)
        return mapped(json = json, deserializer = deserializer, element = element, tree = tree)
    }

    /**
     * Returns the JSON configuration that reads content and writes what is no typed body, such as a problem or a form.
     *
     * @param json the JSON configuration of the codecs.
     * @return for the default one a configuration that reads a missing member as null and writes defaults, or else
     * [json] itself.
     * @since 2.1.0
     */
    public fun tolerant(json: Json): Json = DefaultJson.tolerantOf(json)

    /**
     * Returns the number [text] writes, with every digit of it.
     *
     * @param text the text, which may come from an attacker.
     * @return the number, or `null` if [text] is no number of RFC 8259 or lies outside the range of a `Double`.
     * @since 2.1.0
     */
    public fun numberOrNull(text: String): JsonPrimitive? {
        val isNumber = JsonNumbers.isNumber(text) && JsonNumbers.isFinite(text)
        return text.takeIf { isNumber }?.let(::JsonUnquotedLiteral)
    }

    /**
     * Returns the object with [members], which stays fast however their names were chosen.
     *
     * @param members the members in order, whose names may come from an attacker.
     * @return the object, or `null` if a name repeats.
     * @since 2.1.0
     */
    public fun objectOrNull(members: List<Pair<String, JsonElement>>): JsonObject? {
        val collected = Members<String, JsonElement>()
        val isUnique = members.all { [name, value] -> collected.add(name, value) }
        return JsonObject(collected.build()).takeIf { isUnique }
    }

    internal fun parsed(json: Json, text: String, limits: TreeLimits): Decoding<JsonElement> =
        JsonReader(text, limits, JsonDialect(json.configuration)).read()

    private fun <T> mapped(
        json: Json,
        deserializer: DeserializationStrategy<T>,
        element: JsonElement,
        tree: TypedTree,
    ): Decoding<T> = when (val fitted = tree.fitted(deserializer.descriptor, element)) {
        is Decoding.Failed -> fitted
        is Decoding.Decoded -> attempt { tolerant(json).decodeFromJsonElement(deserializer, fitted.value) }
    }

    private fun <T> attempt(read: () -> T): Decoding<T> = isolated(read).fold(
        onSuccess = { value -> Decoding.Decoded(value) },
        onFailure = { failure -> Decoding.Failed(JsonFailures.reasonOf(failure)) },
    )
}
