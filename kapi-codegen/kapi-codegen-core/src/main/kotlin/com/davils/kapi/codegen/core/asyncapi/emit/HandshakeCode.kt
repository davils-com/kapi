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

package com.davils.kapi.codegen.core.asyncapi.emit

import com.davils.kapi.codegen.core.asyncapi.plan.ChannelPlan
import com.davils.kapi.codegen.core.asyncapi.plan.HandshakeField
import com.davils.kapi.codegen.core.asyncapi.plan.ScalarType
import com.davils.kapi.codegen.core.emit.PatternTable
import com.davils.kapi.codegen.core.emit.RuleCode
import com.davils.kapi.codegen.core.emit.Subject
import com.davils.kapi.codegen.core.emit.Texts
import com.davils.kapi.codegen.core.model.plan.RulePlan
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.joinToCode

private val kinds: Map<ScalarType, ScalarKind> = mapOf(
    ScalarType.Text to ScalarKind.Text,
    ScalarType.Int to ScalarKind.Int,
    ScalarType.Long to ScalarKind.Long,
    ScalarType.Double to ScalarKind.Double,
    ScalarType.Flag to ScalarKind.Flag,
)

internal class HandshakeCode(patterns: PatternTable) {
    private val rules: RuleCode = RuleCode(patterns)

    fun refusals(plan: ChannelPlan): List<CodeBlock> {
        val chosen = plan.parameters.filter { parameter -> parameter.choices.isNotEmpty() }
        val paths = chosen.map { [_, member, _, values] -> CodeBlock.of("%N !in setOf(%L)", member, choices(values)) }
        return paths + plan.handshake.flatMap(::refusals)
    }

    fun refusals(field: HandshakeField): List<CodeBlock> {
        val isParsed = Scalars.parser(field.type) != null
        val missing = CodeBlock.of("%N == null", field.member).takeIf { field.isRequired }
        val invalid = CodeBlock.of("%N != null && %N == null", field.member + TEXT_SUFFIX, field.member)
        val isUnchecked = isParsed && !field.isRequired
        val present = CodeBlock.of("%N != null && ", field.member).takeIf { !field.isRequired } ?: CodeBlock.of("")
        val broken = broken(field).map { condition -> CodeBlock.of("%L%L", present, condition) }
        return listOfNotNull(missing, invalid.takeIf { isUnchecked }) + broken
    }

    private fun broken(field: HandshakeField): List<CodeBlock> {
        val kind = kinds.getValue(field.type)
        val subject = Subject(value = CodeBlock.of("%N", field.member), property = field.member, depth = 0)
        val chosen = CodeBlock.of("%N !in setOf(%L)", field.member, choices(field.choices))
        val unequal = field.accepted.map { value -> rules.condition(RulePlan.Constant(value), kind, subject) }
        val none = CodeBlock.of("(%L)", unequal.joinToCode(" && ")).takeIf { unequal.isNotEmpty() }
        val ruled = field.rules.map { rule -> rules.condition(rule, kind, subject) }
        val isMeasured = field.type == ScalarType.Double && ruled.isNotEmpty()
        val infinite = CodeBlock.of("!%N.isFinite()", field.member).takeIf { isMeasured }
        return listOfNotNull(chosen.takeIf { field.choices.isNotEmpty() }, none, infinite) + ruled
    }

    private fun choices(values: List<String>): CodeBlock = values.map(Texts::literal).joinToCode(", ")

    companion object {
        const val TEXT_SUFFIX: String = "Text"
    }
}
