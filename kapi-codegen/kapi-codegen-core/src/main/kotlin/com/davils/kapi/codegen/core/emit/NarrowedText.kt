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

private const val PUBLIC: String = "public "

private const val LINE: Char = '\n'

private const val ANNOTATION: Char = '@'

private const val NOWHERE: Int = Int.MAX_VALUE

private val narrowing: List<String> = listOf("internal ", "private ")

internal class NarrowedText(private val source: String) {
    private val written: StringBuilder = StringBuilder(source.length)

    private var lexeme: Lexeme = Lexeme.Code

    private var index: Int = 0

    private var narrowed: Int = NOWHERE

    fun written(): String {
        while (index < source.length) index += step()
        return written.toString()
    }

    private fun step(): Int {
        if (isLineStart()) enterLine()
        if (isRedundant()) return PUBLIC.length
        val [end, next] = lexeme.stepAt(source, index) ?: LexemeStep(end = index + 1, next = lexeme)
        val width = end - index
        written.append(source, index, end)
        lexeme = next
        return width
    }

    private fun isLineStart(): Boolean {
        val isFirst = index == 0 || source[index - 1] == LINE
        return isFirst && lexeme == Lexeme.Code
    }

    private fun enterLine() {
        val end = source.indexOf(LINE, index).takeIf { found -> found >= 0 } ?: source.length
        val line = source.substring(startIndex = index, endIndex = end)
        val declaration = line.trimStart()
        val first = declaration.firstOrNull() ?: return
        val indent = line.length - declaration.length
        val isDeclaration = first.isLetter() || first == ANNOTATION
        if (!isDeclaration || indent > narrowed) return
        narrowed = indent.takeIf { narrowing.any(declaration::startsWith) } ?: NOWHERE
    }

    private fun isRedundant(): Boolean {
        val isModifier = lexeme == Lexeme.Code && source.startsWith(PUBLIC, index)
        val isNarrowed = narrowed != NOWHERE
        return isModifier && isNarrowed && written.substring(written.lastIndexOf(LINE) + 1).isBlank()
    }
}
