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

package com.davils.kapi.codegen.core.emit

import com.squareup.kotlinpoet.CodeBlock

private const val MOST_LENGTH: Int = 16_384

internal object TextParts {
    fun listed(text: String): CodeBlock {
        val code = CodeBlock.builder()
        code.add("listOf(\n⇥")
        partsOf(text).forEach { part -> code.add("%L,\n", Texts.exact(part)) }
        code.add("⇤)")
        return code.build()
    }

    private fun partsOf(text: String): List<String> = buildList {
        var start = 0
        while (start < text.length) {
            val limit = minOf(a = start + MOST_LENGTH, b = text.length)
            val isSplit = text[limit - 1].isHighSurrogate()
            val end = (limit - 1).takeIf { isSplit } ?: limit
            add(text.substring(startIndex = start, endIndex = end))
            start = end
        }
    }
}
