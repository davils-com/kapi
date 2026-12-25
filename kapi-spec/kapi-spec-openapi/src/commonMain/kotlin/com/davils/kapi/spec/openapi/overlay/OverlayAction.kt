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

package com.davils.kapi.spec.openapi.overlay

import com.davils.kaml.core.limit.yamlLimits
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.document.YamlDocumentLimitException
import com.davils.kaml.document.path.JsonPath
import com.davils.kaml.document.path.JsonPathMatch
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.openapi.diagnostic.Findings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.violation.ViolationCode

private const val INITIAL_STEPS: Long = 1024L

private const val STEP_GROWTH: Long = 4L

private const val QUERY_STEPS_PER_STEP: Long = 16L

private const val QUERY_STEPS: String = "maximumQuerySteps"

internal class OverlayAction(
    val target: JsonPath,
    val update: YamlNode?,
    private val place: OverlayPlace,
) {
    fun matches(root: YamlNode, budget: WorkBudget): List<JsonPathMatch> {
        var steps = INITIAL_STEPS
        var matches = matchesWithin(steps, root, budget)
        while (matches == null) {
            steps = (steps * STEP_GROWTH).coerceAtMost(target.limits.maximumQuerySteps)
            matches = matchesWithin(steps, root, budget)
        }
        return matches
    }

    private fun matchesWithin(steps: Long, root: YamlNode, budget: WorkBudget): List<JsonPathMatch>? {
        budget.spend(steps / QUERY_STEPS_PER_STEP)
        val bounded = JsonPath.parse(target.expression, yamlLimits(target.limits) { maximumQuerySteps = steps })
        return try {
            bounded.query(root)
        } catch (exceeded: YamlDocumentLimitException) {
            val isGrowable = exceeded.limit == QUERY_STEPS && steps < target.limits.maximumQuerySteps
            if (!isGrowable) throw exceeded
            null
        }
    }

    fun report(findings: Findings, code: ViolationCode, message: String) {
        place.report(findings, code, message)
    }
}
