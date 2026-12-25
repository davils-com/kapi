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

package com.davils.kapi.codegen.core.emit

import com.davils.kapi.codegen.core.ModelKind
import com.davils.kapi.codegen.core.model.plan.FileShapes
import com.davils.kapi.codegen.core.model.plan.PropertyPlan
import com.davils.kapi.codegen.core.model.plan.RulePlan
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.joinToCode

private const val NOT_NULL: String = "must not be null"

private const val TEXT: String = "text"

private val it: CodeBlock = CodeBlock.of("it")

internal class ValidationCode(patterns: PatternTable) {
    private val rules: RuleCode = RuleCode(patterns)

    fun property(property: PropertyPlan): CodeBlock {
        if (property.isPatch) return patch(property)
        return stored(property.type, property.name)
    }

    fun stored(use: TypeUse, name: String): CodeBlock = checks(use, Subject(CodeBlock.of("%N", name), name, depth = 0))

    fun value(use: TypeUse, name: String): CodeBlock = value(use, Subject(it, name, depth = 1))

    fun located(use: TypeUse, name: String): CodeBlock = value(use, root(name))

    fun whole(use: TypeUse, name: String): CodeBlock = checks(use, root(name))

    fun text(use: TypeUse, name: String): CodeBlock {
        val checks = checks(use, Subject(CodeBlock.of(TEXT), name, depth = 1))
        if (checks.isEmpty()) return checks
        val code = CodeBlock.builder()
        code.add("val %N = it.%M()\n", TEXT, Kotlin.decodeToString)
        code.add(checks)
        return code.build()
    }

    private fun value(use: TypeUse, subject: Subject): CodeBlock {
        val named = use.shape as? TypeShape.Named
        val isValidated = named != null && named.kind != ModelKind.Enum
        if (isValidated) return CodeBlock.of("")
        return checks(use, subject)
    }

    private fun root(name: String): Subject = Subject(value = it, property = name, depth = 1, isLocated = true)

    private fun patch(property: PropertyPlan): CodeBlock {
        val value = Subject(CodeBlock.of("%N.value", property.name), property.name, depth = 0)
        val inner = checks(property.type.copy(isNullable = false), value)
        val code = CodeBlock.builder()
        if (!property.type.isNullable) {
            val cleared = CodeBlock.of("%N is %T.Null", property.name, Kotlin.patch)
            code.add("if (%L) fail(::%N, %S, %T.NOT_NULL)\n", cleared, property.name, NOT_NULL, Kotlin.codes)
        }
        if (inner.isNotEmpty()) {
            code.beginControlFlow("if (%N is %T.Value)", property.name, Kotlin.patch)
            code.add(inner)
            code.endControlFlow()
        }
        return code.build()
    }

    private fun checks(use: TypeUse, subject: Subject): CodeBlock {
        val scalar = use.shape as? TypeShape.Scalar
        val kind = scalar?.kind ?: ScalarKind.Json
        val measured = subject.content().takeIf { use.shape == FileShapes.single } ?: subject
        val [costly, cheap] = use.rules.partition(::isCostly)
        val rest = CodeBlock.builder()
        costly.forEach { rule -> rest.add(rules.of(rule, kind, measured)) }
        rest.add(nested(use.shape, subject))
        val body = CodeBlock.builder()
        cheap.forEach { rule -> body.add(rules.of(rule, kind, measured)) }
        body.add(limited(cheap, measured, rest.build()))
        val block = body.build()
        val isGuarded = use.isNullable && block.isNotEmpty()
        if (!isGuarded) return block
        val guard = CodeBlock.builder()
        guard.beginControlFlow("if (%L != null)", subject.value)
        guard.add(block)
        guard.endControlFlow()
        return guard.build()
    }

    private fun isCostly(rule: RulePlan): Boolean = rule is RulePlan.Pattern || rule == RulePlan.Unique

    private fun limited(cheap: List<RulePlan>, subject: Subject, rest: CodeBlock): CodeBlock {
        val limits = cheap.filterIsInstance<RulePlan.Limit>().filterNot { limit -> limit.kind.isMinimum }
        if (limits.isEmpty() || rest.isEmpty()) return rest
        val kept = limits.map { limit -> rules.kept(limit, subject) }
        val guard = CodeBlock.builder()
        guard.beginControlFlow("if (%L)", kept.joinToCode(" && "))
        guard.add(rest)
        guard.endControlFlow()
        return guard.build()
    }

    private fun nested(shape: TypeShape, subject: Subject): CodeBlock = when (shape) {
        is TypeShape.Named -> named(shape, subject)
        is TypeShape.Items -> each(subject, shape.item, subject.items())
        is TypeShape.Entries -> each(subject, shape.value, subject.entries())
        is TypeShape.Scalar, is TypeShape.External -> CodeBlock.of("")
    }

    private fun named(shape: TypeShape.Named, subject: Subject): CodeBlock {
        if (shape.kind == ModelKind.Enum) {
            return rules.failure(
                condition = CodeBlock.of("!%L.isKnown", subject.value),
                subject = subject,
                message = "must be one of the values this API knows",
                code = "ENUM",
            )
        }
        val validate = CodeBlock.of("with(%L) { validate() }", subject.value)
        val within = CodeBlock.of("within(::%N) { %L }\n", subject.property, validate)
        return within.takeIf { subject.isProperty } ?: CodeBlock.of("%L\n", validate)
    }

    private fun each(subject: Subject, item: TypeUse, loop: CodeBlock): CodeBlock {
        val inner = checks(item, subject.item())
        if (inner.isEmpty()) return inner
        val block = CodeBlock.builder()
        block.add("%L { %N ->\n", loop, subject.itemName)
        block.indent()
        block.add(inner)
        block.unindent()
        block.add("}\n")
        return block.build()
    }
}
