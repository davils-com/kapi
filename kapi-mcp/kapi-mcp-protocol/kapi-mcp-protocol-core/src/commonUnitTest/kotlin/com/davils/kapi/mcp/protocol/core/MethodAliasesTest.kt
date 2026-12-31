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

package com.davils.kapi.mcp.protocol.core

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class MethodAliasesTest : FunSpec({
    test("a method the SDK refuses gets another name and back") {
        listOf("tasks/get", "tasks/cancel").forEach { method ->
            val alias = MethodAliases.aliasOf(method)
            alias shouldBe "com.davils.kapi/$method"
            MethodAliases.methodOf(alias) shouldBe method
        }
    }

    test("every other name stays") {
        listOf("tasks/update", "tools/call", "com.davils.kapi/tools/call").forEach { method ->
            MethodAliases.aliasOf(method) shouldBe method
            MethodAliases.methodOf(method) shouldBe method
        }
    }
})
