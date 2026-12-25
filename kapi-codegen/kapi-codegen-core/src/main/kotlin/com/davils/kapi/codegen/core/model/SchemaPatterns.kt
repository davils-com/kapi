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

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.model.plan.RulePlan
import com.davils.kapi.runtime.core.pattern.PatternCompilation
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

private const val ENGINE: String =
    "; the generated validate() matches patterns only with the linear engine of kapi-runtime-core"

internal class SchemaPatterns(private val scope: PlanScope) {
    private val seen: MutableMap<RulePlan, RulePlan> = mutableMapOf()

    fun shared(rules: List<RulePlan>): List<RulePlan> = rules.map { rule ->
        rule.takeUnless { found -> found is RulePlan.Pattern } ?: seen.getOrPut(rule) { rule }
    }

    fun audit(definition: SchemaDefinition, rules: List<RulePlan>) {
        rules.filterIsInstance<RulePlan.Pattern>().forEach { rule -> audit(definition, rule) }
    }

    private fun audit(definition: SchemaDefinition, rule: RulePlan.Pattern) {
        val refused = rule.compilation as? PatternCompilation.Refused ?: return
        scope.findings.error(CodegenCodes.SCHEMA_UNSUPPORTED, refused.message + ENGINE, definition.location)
    }
}
