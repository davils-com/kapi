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

package com.davils.kapi.mcp.operation.internal

private val variable: Regex = Regex("""\{([^{}/]+)}""")

internal sealed interface PathPiece {
    data class Literal(val text: String) : PathPiece

    data class Variable(val name: String) : PathPiece

    companion object {
        fun of(path: String): List<PathPiece> = buildList {
            var start = 0
            variable.findAll(path).forEach { match ->
                literal(path.substring(startIndex = start, endIndex = match.range.first))
                add(Variable(match.groupValues[1]))
                start = match.range.last + 1
            }
            literal(path.substring(start))
        }

        private fun MutableList<PathPiece>.literal(text: String) {
            if (text.isNotEmpty()) add(Literal(text))
        }
    }
}
