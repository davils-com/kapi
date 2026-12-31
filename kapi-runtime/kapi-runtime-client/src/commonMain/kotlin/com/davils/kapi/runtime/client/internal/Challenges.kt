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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.oauth.AuthenticationChallenge
import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kore.core.annotation.DavilsInternal

private const val DPOP: String = "dpop"

private const val QUOTE: Char = '"'

private const val ESCAPE: Char = '\\'

internal object Challenges {
    fun of(lines: List<String>): List<AuthenticationChallenge> = lines.flatMap(::challengesIn)

    fun dpopError(lines: List<String>): String? {
        val challenges = of(lines).filter { challenge -> challenge.isOf(DPOP) }
        return challenges.firstNotNullOfOrNull(AuthenticationChallenge::error)
    }

    private fun challengesIn(line: String): List<AuthenticationChallenge> {
        val found = mutableListOf<Pair<String, Map<String, String>>>()
        itemsOf(line).forEach { item ->
            val token = item.takeWhile(FieldSyntax::isTokenChar)
            val rest = item.substring(token.length).trimStart()
            val isScheme = token.isNotEmpty() && !rest.startsWith('=')
            if (isScheme) found += token to emptyMap()
            val parameter = rest.takeIf { isScheme } ?: item
            val isNamed = '=' in parameter && found.isNotEmpty()
            if (isNamed) found += extended(found.removeLast(), parameter)
        }
        return found.map { [scheme, parameters] -> AuthenticationChallenge(scheme, parameters) }
    }

    private fun extended(
        challenge: Pair<String, Map<String, String>>,
        parameter: String,
    ): Pair<String, Map<String, String>> {
        val [scheme, known] = challenge
        return scheme to mapOf(nameOf(parameter) to valueOf(parameter)) + known
    }

    private fun nameOf(parameter: String): String {
        val name = parameter.substringBefore('=').trimEnd()
        return name.lowercase()
    }

    private fun valueOf(parameter: String): String {
        val raw = parameter.substringAfter('=').trim()
        val quoted = raw.takeIf { text -> text.length > 1 && text.first() == QUOTE && text.last() == QUOTE }
        return quoted?.run { unescaped(substring(startIndex = 1, endIndex = lastIndex)) } ?: raw
    }

    private fun unescaped(text: String): String = buildString {
        var isEscaped = false
        text.forEach { char ->
            isEscaped = char == ESCAPE && !isEscaped
            if (!isEscaped) append(char)
        }
    }

    private fun itemsOf(line: String): List<String> {
        val items = mutableListOf(StringBuilder())
        var isQuoted = false
        var isEscaped = false
        line.forEach { char ->
            if (char == QUOTE && !isEscaped) isQuoted = !isQuoted
            isEscaped = isQuoted && char == ESCAPE && !isEscaped
            val isSeparator = char == ',' && !isQuoted
            if (isSeparator) items += StringBuilder()
            if (!isSeparator) items.last().append(char)
        }
        return items.map { item -> item.trim().toString() }
    }
}
