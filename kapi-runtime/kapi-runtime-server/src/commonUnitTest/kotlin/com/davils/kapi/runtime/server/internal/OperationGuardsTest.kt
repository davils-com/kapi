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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.local.apiServer
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.kotest.matchers.types.shouldNotBeSameInstanceAs

private const val OK: Int = 200

private val probe: Operation = Operation(name = "probe", method = "GET", path = "/probe") { reply(OK) }

private fun guardOf(operation: Operation): OperationGuard {
    val server = apiServer()
    return OperationGuard(settings = server.settings, operation = operation, context = server.contextOf(operation))
}

class OperationGuardsTest : FunSpec({
    test("an operation has one guard, also when two ask for it at once") {
        val others = mutableListOf<() -> Unit>()
        val guards = OperationGuards { operation ->
            others.removeFirstOrNull()?.invoke()
            guardOf(operation)
        }
        val seen = mutableListOf<OperationGuard>()
        others += { seen += guards.of(probe) }
        val guard = guards.of(probe)
        guard shouldBeSameInstanceAs seen.single()
        guards.of(probe) shouldBeSameInstanceAs guard
        guardOf(probe) shouldNotBeSameInstanceAs guard
    }
})
