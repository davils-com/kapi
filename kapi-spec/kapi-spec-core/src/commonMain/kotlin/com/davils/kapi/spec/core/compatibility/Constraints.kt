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

package com.davils.kapi.spec.core.compatibility

import com.davils.kore.core.annotation.DavilsInternal

internal object Constraints {
    private val values: List<(SchemaView) -> Any?> = listOf(
        SchemaView::target,
        SchemaView::isAccepting,
        SchemaView::opaque,
        SchemaView::types,
        SchemaView::format,
        SchemaView::pattern,
        SchemaView::enumeration,
        SchemaView::constant,
        SchemaView::minLength,
        SchemaView::maxLength,
        SchemaView::minimum,
        SchemaView::maximum,
        SchemaView::multipleOf,
        SchemaView::minItems,
        SchemaView::maxItems,
        SchemaView::minProperties,
        SchemaView::maxProperties,
        SchemaView::additionalProperties,
        SchemaView::items,
    )

    private val flags: List<(SchemaView) -> Boolean> = listOf(
        SchemaView::isUnresolved,
        SchemaView::hasUniqueItems,
        { view -> view.required.isNotEmpty() },
        { view -> view.properties.isNotEmpty() },
        { view -> view.dependentRequired.isNotEmpty() },
        { view -> view.conditions.isNotEmpty() },
        { view -> view.details.isNotEmpty() },
    )

    fun isAnything(view: SchemaView): Boolean {
        val hasAlternatives = view.allOf.isNotEmpty() || view.anyOf.isNotEmpty() || view.oneOf.isNotEmpty()
        val isFree = !hasAlternatives && view.discriminator == null && hasNone(view)
        return isFree || view.isAccepting == true
    }

    fun onlyMember(view: SchemaView): SchemaView? {
        val member = view.allOf.singleOrNull()
        return member?.takeIf { isOnlyJoined(view) }
    }

    fun partsOf(view: SchemaView, other: SchemaView): List<SchemaView>? {
        val isJoined = isOnlyJoined(view) || isOnlyJoined(other)
        val isWhole = view.allOf.isEmpty() && !isAnything(view)
        val parts = view.allOf.takeIf { isOnlyJoined(view) } ?: listOf(view).takeIf { isWhole }
        return parts?.takeIf { isJoined }
    }

    private fun isOnlyJoined(view: SchemaView): Boolean {
        val isAlone = view.anyOf.isEmpty() && view.oneOf.isEmpty() && view.discriminator == null
        return isAlone && view.allOf.isNotEmpty() && hasNone(view)
    }

    fun choiceOf(view: SchemaView): Choice? {
        val isAlone = view.allOf.isEmpty() && (view.anyOf.isEmpty() || view.oneOf.isEmpty())
        val any = view.anyOf.takeIf { schemas -> schemas.isNotEmpty() }?.let { schemas -> Choice("anyOf", schemas) }
        val one = view.oneOf.takeIf { schemas -> schemas.isNotEmpty() }?.let { schemas -> Choice("oneOf", schemas) }
        return (any ?: one)?.takeIf { isAlone && hasNone(view) }
    }

    private fun hasNone(view: SchemaView): Boolean =
        values.all { read -> read(view) == null } && flags.none { read -> read(view) }
}
