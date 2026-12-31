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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.value.ExtensionName
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.path.Operation

private const val NAME: String = "name"
private const val KIND: String = "as"
private const val URI: String = "uri"
private const val HINTS: String = "hints"
private const val APPROVAL: String = "approval"
private const val FIXED: String = "fixed"
private const val HIDDEN: String = "hidden"
private val keyword: ExtensionName = ExtensionName("x-kapi-mcp")

internal class ToolView(operation: Operation) {
    private val mark: Value? = operation.extensions[keyword]
    private val entries: Map<String, Value> = (mark as? Value.Mapping)?.entries.orEmpty()
    private val chosen: Value? = entries[NAME] ?: mark

    val isOffered: Boolean = mark != null && (mark as? Value.Flag)?.isTrue != false

    val hasName: Boolean = chosen is Value.Text

    val name: String = textOf(chosen).ifEmpty { operation.operationId.orEmpty() }

    val address: List<String> = listOf(textOf(entries[KIND]).ifEmpty { "tool" }, textOf(entries[URI]))

    val fixed: Map<String, Value> = (entries[FIXED] as? Value.Mapping)?.entries.orEmpty()

    val hidden: Set<String> = itemsOf(entries[HIDDEN]).mapTo(mutableSetOf(), ::textOf)

    val effects: List<Value?> = listOf(entries[HINTS], entries[APPROVAL])

    private fun itemsOf(value: Value?): List<Value> = (value as? Value.Sequence)?.items.orEmpty()

    private fun textOf(value: Value?): String = (value as? Value.Text)?.value.orEmpty()
}
