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

package com.davils.kapi.codegen.core.emit.client

import com.davils.kapi.codegen.core.emit.Kotlin
import com.davils.kapi.codegen.core.operation.plan.DeliveryPlan
import com.davils.kapi.codegen.core.operation.plan.SecurityPlan
import com.davils.kapi.codegen.core.operation.plan.TimeoutPlan
import com.davils.kore.core.concurrency.Criticality
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.joinToCode

internal object CallTraits {
    fun accepted(types: List<String>): CodeBlock {
        val code = CodeBlock.builder()
        types.toSortedSet().forEach { type -> code.add("accept(%T.of(%S))\n", ClientTypes.mediaRange, type) }
        return code.build()
    }

    fun delivery(plan: DeliveryPlan): CodeBlock {
        val code = CodeBlock.builder()
        plan.timeout?.let { timeout -> code.add("timeout(%L)\n", limits(timeout)) }
        val repetition = when (plan.isIdempotent) {
            true -> "idempotent()\n"
            false -> "isIdempotent = false\n"
            null -> ""
        }
        code.add(repetition)
        return code.build()
    }

    fun security(alternatives: List<List<SecurityPlan>>): CodeBlock {
        val code = CodeBlock.builder()
        alternatives.forEach { alternative -> code.add("security(listOf(%L))\n", uses(alternative)) }
        return code.build()
    }

    fun criticality(level: Criticality?): CodeBlock {
        val named = level?.let { found -> CodeBlock.of("criticality = %T.%L\n", Kotlin.criticality, found.name) }
        return named ?: CodeBlock.of("")
    }

    private fun limits(plan: TimeoutPlan): CodeBlock {
        val parts = listOf("request" to plan.request, "connect" to plan.connect, "socket" to plan.socket)
        val set = parts.mapNotNull { [name, millis] ->
            millis?.let { value -> CodeBlock.of("%L = %L.%M", name, value, ClientTypes.milliseconds) }
        }
        return set.joinToCode(", ")
    }

    private fun uses(alternative: List<SecurityPlan>): CodeBlock {
        val presented = alternative.filterNot(SecurityPlan::isOfConnection)
        val uses = presented.map { use ->
            CodeBlock.of("%T(%S, %L)", ClientTypes.securityUse, use.scheme, placement(use))
        }
        return uses.joinToCode(", ")
    }

    private fun placement(use: SecurityPlan): CodeBlock {
        val name = use.name ?: return CodeBlock.of("%T.%L", ClientTypes.placement, use.placement)
        return CodeBlock.of("%T.%L(%S)", ClientTypes.placement, use.placement, name)
    }
}
