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

package com.davils.kapi.spec.openapi.validation

import com.davils.kapi.runtime.core.pattern.PatternCompilation
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.schema.PatternReview
import com.davils.kore.core.annotation.DavilsInternal

internal object PatternRules {
    private const val INVALID: String = "A pattern is no regular expression of ECMA-262"

    private const val UNSUPPORTED: String =
        "A pattern needs what kapi cannot match in linear time, so no value is checked against it"

    fun check(scope: RuleScope) {
        val review = PatternReview(scope.limits.maximumPatternLength, scope.budget)
        scope.all<SchemaDefinition>().forEach { schema ->
            val patterns = listOfNotNull(schema.pattern) + schema.patternProperties.keys
            patterns.forEach { pattern -> pattern(scope = scope, schema = schema, pattern = pattern, review = review) }
        }
    }

    private fun pattern(scope: RuleScope, schema: SchemaDefinition, pattern: String, review: PatternReview) {
        if (review.isTooLong(pattern)) {
            val limit = scope.limits.maximumPatternLength
            val message = "A pattern of ${pattern.length} characters is longer than the $limit a reading accepts"
            return scope.report(DiagnosticCodes.LIMIT_PATTERN_LENGTH, message, schema)
        }
        review.refusal(pattern)?.let { refused -> refused(scope, schema, refused) }
    }

    private fun refused(scope: RuleScope, schema: SchemaDefinition, refused: PatternCompilation.Refused) {
        val isInvalid = !refused.reason.isValidSyntax
        val invalid = DiagnosticCodes.SCHEMA_PATTERN_INVALID.takeIf { isInvalid }
        val reason = INVALID.takeIf { isInvalid } ?: UNSUPPORTED
        scope.report(invalid ?: DiagnosticCodes.SCHEMA_PATTERN_UNSUPPORTED, "$reason: ${refused.message}", schema)
    }
}
