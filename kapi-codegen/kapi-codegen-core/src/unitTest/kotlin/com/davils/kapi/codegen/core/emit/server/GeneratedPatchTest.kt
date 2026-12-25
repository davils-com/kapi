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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.fixture.ServedScenario
import com.davils.kapi.codegen.core.fixture.ServedScenarios
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class GeneratedPatchTest : FunSpec({
    test("a merge patch tells an absent property from a null one at every level of its objects") {
        val played = ServedScenarios.run(ServedScenario("patch")) as? List<*>

        played.orEmpty() shouldBe listOf(
            "address=city=Köln",
            "address=street=null city=Köln",
            "address=country=(name=null)",
            "address=null",
            "labels={a=null, b=x}",
            "homes={a=street=null, b=null}",
            "previous=[Bonn]",
        )
    }
})
