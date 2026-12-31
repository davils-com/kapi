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

import com.davils.kapi.codegen.core.tool.plan.ToolHint
import com.davils.kapi.spec.core.value.Value

private const val NAME: String = "name"
private const val TITLE: String = "title"
private const val DESCRIPTION: String = "description"
private const val AS: String = "as"
private const val URI: String = "uri"
private const val HINTS: String = "hints"
private const val APPROVAL: String = "approval"
private const val FIXED: String = "fixed"
private const val HIDDEN: String = "hidden"
private const val RESOURCE: String = "resource"
private val toolName: Regex = Regex("[A-Za-z0-9_.-]{1,128}")
private val kinds: Set<String> = setOf("tool", RESOURCE)
private val hints: Map<String, ToolHint> = ToolHint.entries.associateBy(ToolHint::keyword)

internal object ToolMarks {
    private val checks: Map<String, (Value) -> Boolean> = mapOf(
        NAME to { value -> isName(textOf(value)) },
        TITLE to ::isLabel,
        DESCRIPTION to ::isLabel,
        AS to { value -> textOf(value) in kinds },
        URI to ::isLabel,
        HINTS to ::isHints,
        APPROVAL to { value -> value is Value.Flag },
        FIXED to { value -> value is Value.Mapping },
        HIDDEN to ::isLabels,
    )

    fun isName(text: String): Boolean = toolName.matches(text)

    fun isMark(value: Value): Boolean = parse(value) != null

    fun parse(value: Value): ToolMark? = when (value) {
        is Value.Flag -> ToolMark(isOffered = value.isTrue)
        is Value.Text -> ToolMark(isOffered = true, name = value.value).takeIf { isName(value.value) }
        is Value.Mapping -> marked(value.entries)
        is Value.Null, is Value.Number, is Value.Sequence -> null
    }

    private fun marked(entries: Map<String, Value>): ToolMark? {
        val isValid = entries.all { [key, value] -> checks[key]?.invoke(value) == true }
        val mark = ToolMark(
            isOffered = true,
            name = entries[NAME]?.let(::textOf),
            title = entries[TITLE]?.let(::textOf),
            description = entries[DESCRIPTION]?.let(::textOf),
            isResource = entries[AS]?.let(::textOf) == RESOURCE,
            uri = entries[URI]?.let(::textOf),
            hints = hintsOf(entries[HINTS]),
            isApprovalRequired = isTrue(entries[APPROVAL]),
            fixed = entriesOf(entries[FIXED]),
            hidden = itemsOf(entries[HIDDEN]).mapTo(mutableSetOf(), ::textOf),
        )
        return mark.takeIf { isValid }
    }

    private fun isHints(value: Value): Boolean {
        val entries = entriesOf(value)
        return entries.isNotEmpty() && entries.all { [key, flag] -> key in hints && flag is Value.Flag }
    }

    private fun hintsOf(value: Value?): Map<ToolHint, Boolean> {
        val known = entriesOf(value).filterKeys { key -> key in hints }
        return known.entries.associate { [key, flag] -> hints.getValue(key) to isTrue(flag) }
    }

    private fun isLabel(value: Value): Boolean = textOf(value).isNotBlank()

    private fun isLabels(value: Value): Boolean {
        val items = itemsOf(value)
        return items.isNotEmpty() && items.all(::isLabel)
    }

    private fun isTrue(value: Value?): Boolean = (value as? Value.Flag)?.isTrue == true

    private fun textOf(value: Value): String = (value as? Value.Text)?.value.orEmpty()

    private fun entriesOf(value: Value?): Map<String, Value> = (value as? Value.Mapping)?.entries.orEmpty()

    private fun itemsOf(value: Value?): List<Value> = (value as? Value.Sequence)?.items.orEmpty()
}
