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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.codegen.core.model.plan.RulePlan
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.core.value.NumberValue

private const val DECIMAL: String = "decimal"

private const val SAFE_INTEGER: Long = 9_007_199_254_740_991L

private val described: Set<String> = setOf("password", "commonmark", "html")

private val typed: Map<String, Set<ScalarKind>> = mapOf(
    "date-time" to setOf(ScalarKind.Instant),
    "byte" to setOf(ScalarKind.Bytes),
    "binary" to setOf(ScalarKind.Bytes),
    "uint64" to setOf(ScalarKind.UnsignedLong),
    "float" to setOf(ScalarKind.Float),
    "double" to setOf(ScalarKind.Double, ScalarKind.Float),
)

private val whole: Map<String, LongRange> = mapOf(
    "int8" to Byte.MIN_VALUE.toLong()..Byte.MAX_VALUE.toLong(),
    "int16" to Short.MIN_VALUE.toLong()..Short.MAX_VALUE.toLong(),
    "int32" to Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong(),
    "int64" to Long.MIN_VALUE..Long.MAX_VALUE,
    "uint8" to 0L..UByte.MAX_VALUE.toLong(),
    "uint16" to 0L..UShort.MAX_VALUE.toLong(),
    "uint32" to 0L..UInt.MAX_VALUE.toLong(),
    "uint64" to 0L..Long.MAX_VALUE,
    "double-int" to -SAFE_INTEGER..SAFE_INTEGER,
)

private val carried: Map<ScalarKind, LongRange> = mapOf(
    ScalarKind.Int to Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong(),
    ScalarKind.Long to Long.MIN_VALUE..Long.MAX_VALUE,
)

internal object SchemaFormats {
    fun bounds(format: String?, kind: ScalarKind, declared: List<RulePlan>): List<RulePlan> {
        val range = whole[format]
        val type = carried[kind]
        if (range == null || type == null) return emptyList()
        val limits = declared.filterIsInstance<RulePlan.Bound>()
        val least = NumberValue.of(range.first).takeIf { range.first > type.first }
        val most = NumberValue.of(range.last).takeIf { range.last < type.last }
        val isAbove = least != null && limits.any { bound -> bound.isMinimum && bound.value >= least }
        val isBelow = most != null && limits.any { bound -> !bound.isMinimum && bound.value <= most }
        return listOfNotNull(
            least?.takeUnless { isAbove }?.let { value -> bound(value, isMinimum = true) },
            most?.takeUnless { isBelow }?.let { value -> bound(value, isMinimum = false) },
        )
    }

    fun unchecked(format: String?, kind: ScalarKind?): String? {
        val isDescribed = format == null || format in described
        val isTyped = kind != null && kind in typed[format].orEmpty()
        val isBounded = kind in carried && format in whole
        if (isDescribed || isTyped || isBounded) return null
        val hint = ", whose value is rounded; name an exact type with x-kapi-type".takeIf { isRounded(format, kind) }
        return "the format ${shown(format)}" + hint.orEmpty()
    }

    private fun isRounded(format: String, kind: ScalarKind?): Boolean =
        format.startsWith(DECIMAL) && kind == ScalarKind.Double

    private fun bound(value: NumberValue, isMinimum: Boolean): RulePlan =
        RulePlan.Bound(isMinimum = isMinimum, value = value, isExclusive = false)
}
