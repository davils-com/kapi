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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.CodegenCodes

internal object ToolTexts {
    const val MOST_TITLE: Int = 256

    fun titleOf(site: ToolSite, mark: ToolMark): String? {
        val texts = listOf(mark.title.orEmpty(), site.operation.summary.orEmpty())
        return firstOf(texts.filter { text -> text.length <= MOST_TITLE })
    }

    fun descriptionOf(site: ToolSite, mark: ToolMark, problems: ToolProblems): String? {
        val operation = site.operation
        val texts = listOf(mark.description, operation.description, operation.summary)
        val description = firstOf(texts.map { text -> text.orEmpty() })
        if (description == null) {
            problems.warn(
                CodegenCodes.TOOL_DESCRIPTION,
                "The operation ${site.name} has no description, by which a model decides when to use its tool",
                operation.location,
            )
        }
        return description
    }

    private fun firstOf(texts: List<String>): String? {
        val trimmed = texts.map(String::trim)
        return trimmed.firstOrNull(String::isNotEmpty)
    }
}
