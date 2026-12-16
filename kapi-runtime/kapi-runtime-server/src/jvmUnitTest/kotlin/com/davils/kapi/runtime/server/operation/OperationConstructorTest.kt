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

package com.davils.kapi.runtime.server.operation

import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.Request
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

private const val OK: Int = 200

private const val PROBE: String = "probe"

private const val PATH: String = "/probe"

class OperationConstructorTest : FunSpec({
    test("keeps the constructor of kapi 1.1 for code compiled against it") {
        val handler: suspend (Request) -> Reply = { reply(OK) }
        val constructor = Operation::class.java.getConstructor(
            String::class.java,
            String::class.java,
            String::class.java,
            List::class.java,
            Boolean::class.javaPrimitiveType,
            Function2::class.java,
        )
        val operation = constructor.newInstance(PROBE, "GET", PATH, emptyList<List<SchemeUse>>(), true, handler)

        operation.isDelivery shouldBe true
        operation.rateLimit.shouldBeNull()
    }
})
