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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.ContributionLimits

internal class UriTemplate private constructor(private val parts: List<TemplatePart>) {
    val variables: List<String> = parts.flatMap(TemplatePart::names)

    fun match(uri: String): Map<String, String>? = uri.takeIf(DefinitionRules::isUri)?.let { text ->
        TemplateMatch(parts, text).values()
    }

    companion object {
        fun parseOrNull(text: String): UriTemplate? {
            val parts = TemplateReader.partsOf(text)
            return parts?.takeIf(::isReadable)?.let(::UriTemplate)
        }

        private fun isReadable(parts: List<TemplatePart>): Boolean {
            val names = parts.flatMap(TemplatePart::names)
            val isUnique = names.distinct().size == names.size && names.size in 1..ContributionLimits.MAX_PARAMETERS
            val isLastQuery = parts.dropLast(1).none { part -> part is TemplatePart.Query }
            val pairs = parts.zipWithNext()
            val isSeparated = pairs.none { [first, second] ->
                first is TemplatePart.Variable && second is TemplatePart.Variable
            }
            return isUnique && isLastQuery && isSeparated
        }
    }
}
