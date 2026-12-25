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

package com.davils.kapi.codegen.core.asyncapi.read

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.asyncapi.GenerationCodes
import com.davils.kapi.codegen.core.asyncapi.plan.ScalarType
import com.davils.kapi.codegen.core.model.NumberLimits
import com.davils.kapi.codegen.core.model.SchemaFormats
import com.davils.kapi.codegen.core.model.SchemaKeywords
import com.davils.kapi.codegen.core.model.plan.LimitKind
import com.davils.kapi.codegen.core.model.plan.RulePlan
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.runtime.core.pattern.Pattern
import com.davils.kapi.runtime.core.pattern.PatternCompilation
import com.davils.kapi.spec.core.value.NumberValue
import com.davils.kapi.spec.core.value.Value

private const val PATTERN: String = "pattern"

private val lengths: LongRange = 0L..Int.MAX_VALUE.toLong()

private val kinds: Map<ScalarType, ScalarKind> = mapOf(
    ScalarType.Text to ScalarKind.Text,
    ScalarType.Int to ScalarKind.Int,
    ScalarType.Long to ScalarKind.Long,
    ScalarType.Double to ScalarKind.Double,
    ScalarType.Flag to ScalarKind.Flag,
)

private val choosing: Set<String> = setOf("const", "enum")

internal class HandshakeRules(private val report: Findings) {
    fun of(schema: Value?, type: ScalarType): List<RulePlan> {
        val declared = when (type) {
            ScalarType.Text -> text(schema)
            ScalarType.Int, ScalarType.Long, ScalarType.Double -> number(schema)
            ScalarType.Flag -> emptyList()
        }
        val kind = kinds.getValue(type)
        val format = Fields.text(schema, "format")
        val rules = declared + SchemaFormats.bounds(format = format, kind = kind, declared = declared)
        SchemaFormats.unchecked(format, kind)?.let { what -> unchecked(schema, what) }
        beyond(schema, rules)
        val validating = SchemaKeywords.shapes + SchemaKeywords.limits + SchemaKeywords.conditions
        val present = (schema as? Value.Mapping)?.entries.orEmpty().keys
        val rest = present.intersect(validating) - choosing - rules.map(RulePlan::keyword)
        rest.forEach { keyword -> unchecked(schema, keyword) }
        return rules
    }

    fun accepted(schema: Value?, type: ScalarType): List<Value> {
        val constant = listOfNotNull(Fields.value(schema, "const"))
        val values = constant.ifEmpty { Fields.items(schema, "enum") }
        val isFitting = values.all { value -> isFitting(value, type) }
        if (!isFitting) unchecked(schema, "a const or an enum of values that do not fit its type")
        return values.takeIf { isFitting }.orEmpty()
    }

    private fun beyond(schema: Value?, rules: List<RulePlan>) {
        NumberLimits.beyond(rules).forEach { what ->
            val text = "The generator has no Kotlin for $what of a parameter of the handshake"
            report.error(GenerationCodes.HANDSHAKE_UNSUPPORTED, text, schema?.location)
        }
    }

    private fun isFitting(value: Value, type: ScalarType): Boolean = when (type) {
        ScalarType.Text -> value is Value.Text
        ScalarType.Int, ScalarType.Long -> value is Value.Number && value.value.toLongOrNull() != null
        ScalarType.Double -> value is Value.Number
        ScalarType.Flag -> value is Value.Flag
    }

    private fun text(schema: Value?): List<RulePlan> = listOfNotNull(
        limit(schema, LimitKind.MinLength),
        limit(schema, LimitKind.MaxLength),
        pattern(schema),
    )

    private fun limit(schema: Value?, kind: LimitKind): RulePlan? {
        val length = Fields.number(schema, kind.keyword)?.toLongOrNull()
        return length?.let { value -> RulePlan.Limit(kind, value.coerceIn(lengths).toInt()) }
    }

    private fun pattern(schema: Value?): RulePlan? {
        val text = Fields.text(schema, PATTERN) ?: return null
        val refused = Pattern.compile(text) as? PatternCompilation.Refused
        refused?.let { found -> report.error(GenerationCodes.HANDSHAKE_UNSUPPORTED, found.message, schema?.location) }
        return RulePlan.Pattern(text)
    }

    private fun number(schema: Value?): List<RulePlan> = listOfNotNull(
        bound(schema, isMinimum = true, isExclusive = false),
        bound(schema, isMinimum = true, isExclusive = true),
        bound(schema, isMinimum = false, isExclusive = false),
        bound(schema, isMinimum = false, isExclusive = true),
        Fields.number(schema, "multipleOf")?.let(RulePlan::MultipleOf),
    )

    private fun bound(schema: Value?, isMinimum: Boolean, isExclusive: Boolean): RulePlan? {
        val sample = RulePlan.Bound(isMinimum = isMinimum, value = NumberValue.of(0L), isExclusive = isExclusive)
        val value = Fields.number(schema, sample.keyword)
        return value?.let { limit -> sample.copy(value = limit) }
    }

    private fun unchecked(schema: Value?, what: String) {
        val text = "The generated server does not check $what of a parameter of the handshake"
        report.warn(CodegenCodes.SCHEMA_UNCHECKED, text, schema?.location)
    }
}
