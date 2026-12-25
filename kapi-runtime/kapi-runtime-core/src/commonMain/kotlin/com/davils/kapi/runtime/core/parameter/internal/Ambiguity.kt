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

package com.davils.kapi.runtime.core.parameter.internal

import com.davils.kapi.runtime.core.internal.FieldGrammar
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.core.parameter.ParameterValue

private const val DOT: Char = '.'

private const val ASSIGN: Char = '='

internal object Ambiguity {
    fun inEntries(format: ParameterFormat, value: ParameterValue): Boolean {
        val isDeep = format.style == ParameterStyle.DeepObject
        val separator = EntryStyle.separator(format.style)
        val isDecodedFirst = separator != Delimited.COMMA && EntryStyle.isJoined(format, value)
        return (isDeep && isAnyKey(value, ::isBracketed)) ||
            (isDecodedFirst && isDelimiterInside(format, value, separator))
    }

    fun inPath(format: ParameterFormat, value: ParameterValue): Boolean {
        val isRepeated = format.style == ParameterStyle.Matrix && format.isExploded
        val isDotted = format.style == ParameterStyle.Label && format.isExploded
        return (isDotted && isAnyPart(value) { part -> DOT in part }) || (!isRepeated && isSingleEmpty(value))
    }

    fun inHeader(format: ParameterFormat, value: ParameterValue): Boolean {
        val isTrimmed = Delimited.flat(value).any { part -> part != FieldGrammar.trimmed(part) }
        val isAssigned = format.isExploded && isAnyKey(value) { key -> ASSIGN in key }
        return isTrimmed || isAssigned || isSingleEmpty(value) || isAnyPart(value) { part -> Delimited.COMMA in part }
    }

    fun inCookie(format: ParameterFormat, value: ParameterValue): Boolean {
        val isRaw = format.style == ParameterStyle.Cookie && EntryStyle.isJoined(format, value)
        return inEntries(format, value) || (isRaw && isAnyPart(value) { part -> Delimited.COMMA in part })
    }

    private fun isBracketed(key: String): Boolean = '[' in key || ']' in key

    private fun isDelimiterInside(format: ParameterFormat, value: ParameterValue, separator: String): Boolean {
        val encoded = UriEncoding.encode(separator)
        return isAnyPart(value) { part ->
            separator in part || (format.isReservedAllowed && part.contains(encoded, ignoreCase = true))
        }
    }

    private fun isAnyPart(value: ParameterValue, predicate: (String) -> Boolean): Boolean =
        value !is ParameterValue.Text && Delimited.flat(value).any(predicate)

    private fun isAnyKey(value: ParameterValue, predicate: (String) -> Boolean): Boolean =
        value is ParameterValue.Fields && value.values.keys.any(predicate)

    private fun isSingleEmpty(value: ParameterValue): Boolean =
        value is ParameterValue.Items && value.values.singleOrNull()?.isEmpty() == true
}
