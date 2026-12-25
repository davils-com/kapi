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

private const val PREFIX: String = "test.compatibility."

internal val narrowedInRequest: Pair<Impact, Impact> = Impact.Breaking to Impact.NonBreaking

internal val widenedInRequest: Pair<Impact, Impact> = Impact.NonBreaking to Impact.Breaking

internal val breaksBoth: Pair<Impact, Impact> = Impact.Breaking to Impact.Breaking

internal fun Pair<SchemaView, SchemaView>.compared(
    direction: Direction = Direction.Request,
    configure: ComparisonBuilder.() -> Unit = {},
): Comparison {
    val builder = ComparisonBuilder()
    builder.configure()
    val log = ChangeLog("test", builder.build())
    SchemaComparison(log).compare(baseline = first, candidate = second, direction = direction)
    return log.comparison()
}

internal fun Comparison.rules(): List<String> = changes.map { change -> change.code.value.removePrefix(PREFIX) }

internal fun Comparison.impacts(): List<Pair<Impact, Impact>> =
    changes.map { change -> change.client to change.provider }
