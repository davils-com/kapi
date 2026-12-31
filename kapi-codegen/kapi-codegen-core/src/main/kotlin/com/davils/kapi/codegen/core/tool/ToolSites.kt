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

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.operation.OperationNames
import com.davils.kapi.codegen.core.options.ToolSelection
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.resolve

internal class ToolSites(private val document: Document, private val selection: ToolSelection) {
    fun offered(): List<ToolSite> {
        val paths = document.paths
        val sorted = paths
            ?.items
            .orEmpty()
            .entries
            .sortedBy { [template, _] -> template.value }
        val sites = sorted.flatMap { [template, item] -> sitesOf(template.value, document.resolve(item)) }
        return sites.filter(::isOffered)
    }

    private fun sitesOf(path: String, item: PathItem): List<ToolSite> =
        OperationNames.methodsOf(item).map { [method, operation] ->
            ToolSite(
                name = OperationNames.nameOf(method, path, operation),
                method = method,
                path = path,
                item = item,
                operation = operation,
                mark = operation.extensions[Keywords.TOOL]?.let(ToolMarks::parse),
            )
        }

    private fun isOffered(site: ToolSite): Boolean {
        val isSelected = when (selection) {
            ToolSelection.Marked -> false
            ToolSelection.ReadOnly -> site.isReading
            ToolSelection.All -> true
        }
        return site.mark?.isOffered ?: isSelected
    }
}
