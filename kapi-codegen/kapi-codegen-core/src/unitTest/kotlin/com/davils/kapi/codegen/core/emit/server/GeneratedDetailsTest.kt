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

private const val REFUSED: String = "status=400"

class GeneratedDetailsTest : FunSpec({
    test("what a document says about unions, forms, parts and headers holds between a generated client and server") {
        val played = ServedScenarios.run(ServedScenario("details")) as? List<*>

        played.orEmpty() shouldBe listOf(
            "PetstoreTruck(load=1, type=Truck)",
            "PetstoreTanker(litres=5, load=1, type=Tanker)",
            REFUSED,
            "PetstoreCat(kind=Cat)",
            "PetstoreDog(kind=hound)",
            "PetstoreDog(kind=Dog)",
            "PetstoreRound(form=Round)",
            "PetstoreOtherShape(form=Hexagon, note=x)",
            "PetstoreOtherShape(form=null, note=y)",
            "absent null null",
            "absent a 1",
            "needed null null",
            "[a, b] null null null",
            "[a] [c] [x, y] 1",
            REFUSED,
            REFUSED,
            "7, gold, 2027-01-01T00:00:00Z, null, secret",
        )
    }
})
