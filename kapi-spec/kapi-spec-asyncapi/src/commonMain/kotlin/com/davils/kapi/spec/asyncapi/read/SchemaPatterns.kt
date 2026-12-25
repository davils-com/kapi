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

package com.davils.kapi.spec.asyncapi.read

import com.davils.kapi.runtime.core.pattern.PatternCompilation
import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kore.core.annotation.DavilsInternal

internal object SchemaPatterns {
    private const val PATTERN: String = "pattern"

    private const val PATTERN_PROPERTIES: String = "patternProperties"

    private const val INVALID: String = "A pattern is no regular expression of ECMA-262"

    private const val UNSUPPORTED: String =
        "A pattern needs what kapi cannot match in linear time, so no value is checked against it"

    fun check(entries: List<Entry>) {
        entries.filter { entry -> entry.key == PATTERN }.forEach { entry ->
            entry.value.text?.let { pattern -> check(entry, pattern) }
        }
        val mapped = entries.filter { entry -> entry.key == PATTERN_PROPERTIES }
        mapped.flatMap { entry -> entry.value.entries() }.forEach { entry -> check(entry, entry.key) }
    }

    private fun check(entry: Entry, pattern: String) {
        val scope = entry.value.scope
        if (scope.patterns.isTooLong(pattern)) {
            val limit = scope.configuration.limits.maximumPatternLength
            val message = "A pattern of ${pattern.length} characters is longer than the $limit a reading accepts"
            return entry.report(DiagnosticCodes.LIMIT_PATTERN_LENGTH, message)
        }
        scope.patterns.refusal(pattern)?.let { refused -> refused(entry, refused) }
    }

    private fun refused(entry: Entry, refused: PatternCompilation.Refused) {
        val isInvalid = !refused.reason.isValidSyntax
        val invalid = DiagnosticCodes.SCHEMA_PATTERN_INVALID.takeIf { isInvalid }
        val reason = INVALID.takeIf { isInvalid } ?: UNSUPPORTED
        entry.report(invalid ?: DiagnosticCodes.SCHEMA_PATTERN_UNSUPPORTED, "$reason: ${refused.message}")
    }
}
