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

package com.davils.kapi.runtime.core.parameter

import com.davils.kapi.runtime.core.internal.FieldGrammar
import com.davils.kapi.runtime.core.internal.PercentCoding
import com.davils.kapi.runtime.core.parameter.internal.Ambiguity
import com.davils.kapi.runtime.core.parameter.internal.CookieStyle
import com.davils.kapi.runtime.core.parameter.internal.Delimited
import com.davils.kapi.runtime.core.parameter.internal.EntryStyle
import com.davils.kapi.runtime.core.parameter.internal.PathStyle
import com.davils.kapi.runtime.core.parameter.internal.UriEncoding
import com.davils.kapi.runtime.core.parameter.internal.toReading
import com.davils.kore.core.annotation.DavilsInternal

private val pathChanges: Set<String> = setOf("", ".", "..")

private const val QUERY_SEPARATOR: String = "&"

private const val ASSIGN: String = "="

private const val ENCODED_DOT: String = "%2E"

/**
 * Writes [value] as one segment of a path in the style of this format, every character that is not unreserved by
 * RFC 3986 percent-encoded.
 *
 * @param value the value.
 * @return the segment, or `null` if it would be empty, `.` or `..`, which would change the path it is put into, or if
 * the style cannot carry the value unambiguously: a list with one empty item, but for an exploded one in the
 * [ParameterStyle.Matrix] style, and a dot in a part of an exploded list or object in the [ParameterStyle.Label] style.
 * A lone surrogate, which has no UTF-8, is refused as well.
 * @since 1.0.0
 */
public fun ParameterFormat.pathSegmentOrNull(value: ParameterValue): String? {
    val segment = PathStyle.segment(this, value).takeIf { Delimited.isWellFormed(value) }
    return segment?.takeUnless { text -> text in pathChanges || Ambiguity.inPath(this, value) }
}

/**
 * Writes [value] as the names and values of a query or a form in the style of this format, not yet encoded.
 *
 * A list or an object that is not exploded becomes one value, in which a delimiter inside a part looks like one between
 * two parts. [entriesOrNull] refuses what a style cannot carry, and [queryEntries] encodes the parts one by one.
 *
 * @param value the value.
 * @return the entries in order; none for an empty list or object.
 * @since 1.0.0
 */
public fun ParameterFormat.entries(value: ParameterValue): List<ParameterEntry> = EntryStyle.entries(this, value)

/**
 * Writes [value] as the names and values of a query like [entries], unless this style cannot carry it unambiguously.
 *
 * @param value the value.
 * @return the entries in order, or `null` if a part of a list or an object holds the space or the pipe that delimits
 * the parts in the [ParameterStyle.SpaceDelimited] or [ParameterStyle.PipeDelimited] style, or a field of a
 * [ParameterStyle.DeepObject] has a bracket in its name, or if a part holds a lone surrogate, which has no UTF-8.
 * @since 2.1.0
 */
public fun ParameterFormat.entriesOrNull(value: ParameterValue): List<ParameterEntry>? =
    entries(value).takeIf { Delimited.isWellFormed(value) && !Ambiguity.inEntries(this, value) }

/**
 * Writes [value] as the names and values of a query, percent-encoded for the query component of RFC 3986.
 *
 * Every character but the unreserved ones is percent-encoded; with [ParameterFormat.isReservedAllowed] the reserved
 * characters and percent-encoded octets stay as they are, except `#`, `&`, `=` and `+`, which would end or change
 * the value. A comma between the parts of a list or an object that is not exploded stays as it is, and one inside a
 * part is encoded. For the styles that cannot tell the two apart and for a lone surrogate, which is replaced here, ask
 * [entriesOrNull] first.
 *
 * @param value the value.
 * @return the encoded entries in order.
 * @since 1.0.0
 */
public fun ParameterFormat.queryEntries(value: ParameterValue): List<ParameterEntry> = entries(value).map { entry ->
    val encode = { text: String -> UriEncoding.encodeQuery(text, isReservedAllowed) }
    val isJoined = entry.encodedValue != null
    val joined = EntryStyle.encodedJoin(Delimited.flat(value), encode).takeIf { isJoined }
    ParameterEntry(name = UriEncoding.encode(entry.name), value = joined ?: encode(entry.value))
}

/**
 * Writes [value] as text to put into a query, such as `color=blue&color=black`, encoded like [queryEntries].
 *
 * @param value the value.
 * @return the query text without a leading `?`; empty for an empty list or object.
 * @since 1.0.0
 */
public fun ParameterFormat.queryText(value: ParameterValue): String =
    queryEntries(value).joinToString(QUERY_SEPARATOR) { entry -> entry.name + ASSIGN + entry.value }

/**
 * Writes [value] as the value of a header field in the simple style.
 *
 * @param value the value.
 * @return the field value, or `null` if a part holds a character a field value cannot carry, such as a line break
 * that would inject another field, or if the value could not be read back: a part with a blank at its edge, a comma in
 * a part of a list or an object, an equals sign in the name of an exploded field and a list with one empty item.
 * @since 1.0.0
 */
public fun ParameterFormat.headerTextOrNull(value: ParameterValue): String? {
    val parts = Delimited.parts(value, isExploded)
    val text = parts.joinToString(Delimited.COMMA)
    return text.takeIf { written -> FieldGrammar.isSafeValue(written) && !Ambiguity.inHeader(this, value) }
}

/**
 * Writes [value] as the pairs of a `Cookie` field, such as `color=blue; size=2`.
 *
 * In the [ParameterStyle.Cookie] style of OpenAPI 3.2 the values are written as they are and must already consist of
 * the cookie octets of RFC 10025; in every other style they are percent-encoded like a form, a comma inside a part of a
 * list or an object that is not exploded, too.
 *
 * @param value the value.
 * @return the cookie pairs, or `null` if a name is no token or a value holds a character a cookie cannot carry, such
 * as a semicolon, a quote, a space or a line break, or if a part holds the delimiter between the parts and the style
 * does not encode it.
 * @since 1.0.0
 */
public fun ParameterFormat.cookieTextOrNull(value: ParameterValue): String? = CookieStyle.text(this, value)

/**
 * Writes [value] as the names and values of the pairs of a `Cookie` field, encoded like [cookieTextOrNull].
 *
 * @param value the value.
 * @return the pairs in order, ready to be sent, or `null` where [cookieTextOrNull] is.
 * @since 2.1.0
 */
public fun ParameterFormat.cookieEntriesOrNull(value: ParameterValue): List<ParameterEntry>? =
    CookieStyle.entries(this, value)

/**
 * Reads the segment of a path as it was sent, not yet percent-decoded, as the value of this format.
 *
 * The parts of a list or an object are split first and decoded afterwards, so an encoded delimiter stays part of the
 * value it is in.
 *
 * @param text the raw segment, or `null` if the path has none.
 * @param shape the shape of the schema.
 * @return the value, [ParameterReading.Absent] for `null` or [ParameterReading.Malformed]; a value with more than 1024
 * parts and one that is no percent-encoded UTF-8 are malformed.
 * @since 2.1.0
 */
public fun ParameterFormat.readRawPath(text: String?, shape: ParameterShape): ParameterReading {
    if (text == null) return ParameterReading.Absent
    val dotted = text.replace(oldValue = ENCODED_DOT, newValue = ".", ignoreCase = true)
    return PathStyle.read(format = this, text = dotted, shape = shape, decode = PercentCoding::decode).toReading()
}

/**
 * Reads the segment of a path as the value of this format.
 *
 * In a decoded segment a delimiter inside a part looks like one between two parts; [readRawPath] tells them apart.
 *
 * @param text the segment, already percent-decoded, or `null` if the path has none.
 * @param shape the shape of the schema.
 * @return the value, [ParameterReading.Absent] for `null` or [ParameterReading.Malformed]; a value with more than 1024
 * parts is malformed.
 * @since 1.0.0
 */
public fun ParameterFormat.readPath(text: String?, shape: ParameterShape): ParameterReading {
    if (text == null) return ParameterReading.Absent
    return PathStyle.read(this, text, shape).toReading()
}

/**
 * Reads the entries of a query as they were sent, not yet percent-decoded, as the value of this format.
 *
 * The parts of a list or an object are split first and decoded afterwards, so an encoded comma stays part of the value
 * it is in. In the [ParameterStyle.SpaceDelimited] and the [ParameterStyle.PipeDelimited] style the delimiter itself is
 * encoded, so the value is decoded first. A plus sign is a space.
 *
 * @param entries the names, already percent-decoded, with every value they have, not decoded.
 * @param shape the shape of the schema.
 * @param fields the names of the properties of an exploded object in the form style.
 * @return the value, [ParameterReading.Absent] or [ParameterReading.Malformed]; a value with more than 1024 parts and
 * one that is no percent-encoded UTF-8 are malformed.
 * @since 2.1.0
 */
public fun ParameterFormat.readRawEntries(
    entries: Map<String, List<String>>,
    shape: ParameterShape,
    fields: Set<String> = emptySet(),
): ParameterReading = EntryStyle.read(
    format = this,
    entries = entries,
    shape = shape,
    names = fields,
    decode = { text -> PercentCoding.decode(text, isPlusSpace = true) },
)

/**
 * Reads the decoded entries of a query or a form as the value of this format.
 *
 * In a decoded value a delimiter inside a part looks like one between two parts; [readRawEntries] tells them apart.
 *
 * @param entries the names with every value they have, already percent-decoded.
 * @param shape the shape of the schema.
 * @param fields the names of the properties of an exploded object in the form style.
 * @return the value, [ParameterReading.Absent] or [ParameterReading.Malformed]; a value with more than 1024 parts is
 * malformed.
 * @since 1.0.0
 */
public fun ParameterFormat.readEntries(
    entries: Map<String, List<String>>,
    shape: ParameterShape,
    fields: Set<String> = emptySet(),
): ParameterReading = EntryStyle.read(format = this, entries = entries, shape = shape, names = fields)

/**
 * Reads the value of a header field in the simple style, dropping the blanks around the value and, for a list or an
 * object, around every part.
 *
 * @param text the field value, or `null` if the request has none.
 * @param shape the shape of the schema.
 * @return the value, [ParameterReading.Absent] or [ParameterReading.Malformed].
 * @since 1.0.0
 */
public fun ParameterFormat.readHeader(text: String?, shape: ParameterShape): ParameterReading {
    if (text == null) return ParameterReading.Absent
    val value = Delimited.value(
        text = FieldGrammar.trimmed(text),
        shape = shape,
        separator = Delimited.COMMA,
        isExploded = isExploded,
        decode = FieldGrammar::trimmed,
    )
    return value.toReading()
}

/**
 * Reads the value of this format from a `Cookie` field.
 *
 * The pairs are separated by semicolons; a pair without `=` belongs to no parameter and is skipped, and a value in
 * quotes loses them. In every style but [ParameterStyle.Cookie] the values are percent-decoded, and a value of this
 * parameter that is no percent-encoded UTF-8 is malformed. The other cookies are not looked at.
 *
 * @param header the value of the `Cookie` field, or `null` if the request has none.
 * @param shape the shape of the schema.
 * @param fields the names of the properties of an exploded object.
 * @return the value, [ParameterReading.Absent] or [ParameterReading.Malformed]; a field with more than 1024 pairs is
 * malformed.
 * @since 1.0.0
 */
public fun ParameterFormat.readCookie(
    header: String?,
    shape: ParameterShape,
    fields: Set<String> = emptySet(),
): ParameterReading = CookieStyle.read(format = this, header = header, shape = shape, names = fields)
