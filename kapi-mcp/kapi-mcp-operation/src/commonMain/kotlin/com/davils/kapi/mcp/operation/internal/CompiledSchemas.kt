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

package com.davils.kapi.mcp.operation.internal

import com.davils.kapi.mcp.core.call.ArgumentProblem
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.schema.Compilation
import com.davils.kapi.spec.schema.CompiledSchema
import com.davils.kapi.spec.schema.Compiler
import com.davils.kapi.spec.schema.OutputUnit
import com.davils.kapi.spec.schema.Validation
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

internal class CompiledSchemas(private val compiler: Compiler) : SchemaCompiler {
    override fun compile(schema: JsonObject): Outcome<SchemaCheck, String> =
        when (val compilation = immediate { compiler.compile(schema) }) {
            is Compilation.Compiled -> Outcome.Success(SchemaCheck { value -> problemsOf(compilation.schema, value) })
            is Compilation.Invalid -> Outcome.Failure(reasonOf(compilation.diagnostics))
        }

    private fun reasonOf(diagnostics: List<Diagnostic>): String =
        diagnostics.joinToString("; ", transform = Diagnostic::message)

    private fun problemsOf(schema: CompiledSchema, value: JsonObject): List<ArgumentProblem> =
        when (val validation = schema.validate(value)) {
            is Validation.Valid -> emptyList()
            is Validation.Invalid -> validation.errors.map(::problemOf)
            is Validation.Refused -> listOf(problemOf(validation))
        }

    private fun problemOf(unit: OutputUnit): ArgumentProblem =
        ArgumentProblem(pointer = unit.instanceLocation.text, message = unit.error)

    private fun problemOf(refusal: Validation.Refused): ArgumentProblem =
        ArgumentProblem(pointer = refusal.instanceLocation.text, message = refusal.message)

    private fun <T> immediate(block: suspend () -> T): T {
        val results = mutableListOf<Result<T>>()
        block.startCoroutine(Continuation(EmptyCoroutineContext, results::add))
        return results.single().getOrThrow()
    }
}
