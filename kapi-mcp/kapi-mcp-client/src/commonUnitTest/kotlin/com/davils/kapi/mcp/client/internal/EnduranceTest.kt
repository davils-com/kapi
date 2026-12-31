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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class EnduranceTest : FunSpec({
    test("a failure that may pass is worth another attempt") {
        val table = listOf(
            RemoteFailure.Unreachable("gone") to true,
            RemoteFailure.TimedOut to true,
            RemoteFailure.Refused(code = -32_603, message = "busy") to true,
            RemoteFailure.Refused(code = -32_601, message = "no") to false,
            RemoteFailure.Rejected(status = 503) to true,
            RemoteFailure.Rejected(status = 400) to false,
            RemoteFailure.Unsupported to false,
        )
        table.forEach { [failure, isTemporary] ->
            Endurance.isTemporary(failure) shouldBe isTemporary
            Endurance.isTemporary(Setback(failure)) shouldBe isTemporary
        }
        Endurance.isTemporary(Setback(RemoteFailure.Unsupported, isPassing = true)) shouldBe true
        Endurance.isTemporary(Setback(RemoteFailure.Unsupported, isSessionLost = true)) shouldBe true
    }
})
