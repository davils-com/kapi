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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private val plain: Regex = Regex("[A-Za-z_][A-Za-z0-9_]*")

internal class TreePath {
    private val steps: ArrayDeque<Any> = ArrayDeque()

    val depth: Int get() = steps.size

    fun <T> within(step: Any, block: () -> T): T {
        steps.addLast(step)
        val result = block()
        steps.removeLast()
        return result
    }

    fun located(reason: String): String {
        if (steps.isEmpty()) return reason
        val path = steps.joinToString(separator = "", prefix = "$", transform = ::shown)
        return "$reason at path ${SafeText.text(path)}"
    }

    private fun shown(step: Any): String {
        val name = step as? String ?: return "[$step]"
        return ".$name".takeIf { plain.matches(name) } ?: "['$name']"
    }
}
