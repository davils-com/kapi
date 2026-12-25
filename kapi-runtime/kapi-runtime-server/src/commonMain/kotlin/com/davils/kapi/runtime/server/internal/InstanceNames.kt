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

package com.davils.kapi.runtime.server.internal

import com.davils.kontinuity.core.InstanceName

private const val SEPARATOR: String = "-"

internal object InstanceNames {
    fun of(component: String, operation: String): String {
        val name = "$component.${wordsOf(operation)}"
        return InstanceName.ofOrNull(name)?.value ?: component
    }

    private fun wordsOf(operation: String): String {
        val separated = operation.indices.joinToString("") { index -> separatedAt(operation, index) }
        val words = separated.split(SEPARATOR).filter(String::isNotEmpty)
        return words.joinToString(SEPARATOR).lowercase()
    }

    private fun separatedAt(operation: String, index: Int): String {
        val char = operation[index]
        val isWordStart = isUpper(char) && index > 0 && !isUpper(operation[index - 1])
        val shown = char.toString().takeIf { isUpper(char) || char in 'a'..'z' || char in '0'..'9' }
        return SEPARATOR.takeIf { isWordStart }.orEmpty() + (shown ?: SEPARATOR)
    }

    private fun isUpper(char: Char): Boolean = char in 'A'..'Z'
}
