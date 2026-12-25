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

package com.davils.kapi.spec.schema.internal.keyword

private const val CHARACTERS_PER_STEP: Long = 16
private const val PAIRS_PER_STEP: Long = 64
private const val LONGEST_NAME: Long = 512
private const val STEPS_PER_PROPERTY: Long = 512
private val propertyEscape: Pair<Char, Char> = '\\' to 'p'

internal object FormatWork {
    private val named: Set<String> = setOf("hostname", "idn-hostname", "email", "idn-email")

    fun of(format: String, text: String): Long {
        val names = nameWork(text.length.toLong()).takeIf { format in named }
        val pattern = text.takeIf { format == "regex" }?.let(::patternWork)
        return 1L + text.length / CHARACTERS_PER_STEP + (names ?: pattern ?: 0L)
    }

    private fun nameWork(length: Long): Long {
        val read = length.coerceAtMost(LONGEST_NAME)
        return read * read / PAIRS_PER_STEP
    }

    private fun patternWork(source: String): Long {
        val pairs = source.lowercase().zipWithNext()
        return source.length + STEPS_PER_PROPERTY * pairs.count { pair -> pair == propertyEscape }
    }
}
