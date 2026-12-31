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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kore.core.validation.violation.ViolationCode

internal class ToolProblems {
    private val refused: MutableList<Pair<String, Location?>> = mutableListOf()
    private val notes: Findings = Findings()

    val all: List<Pair<String, Location?>> get() = refused.toList()

    val warnings: List<Diagnostic> get() = notes.sorted()

    fun add(message: String, location: Location?) {
        refused += message to location
    }

    fun warn(code: ViolationCode, message: String, location: Location?) {
        notes.warn(code, message, location)
    }

    fun take(findings: Findings) {
        val errors = findings.sorted().filter(Diagnostic::isError)
        errors.forEach { found -> add(found.message, found.location) }
    }
}
