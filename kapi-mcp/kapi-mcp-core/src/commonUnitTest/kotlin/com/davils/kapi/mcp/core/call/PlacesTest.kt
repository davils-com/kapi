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

package com.davils.kapi.mcp.core.call

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

@OptIn(DavilsInternal::class)
class PlacesTest : FunSpec({
    test("a principal has only so many places, and all together too") {
        val places = Places(total = 3, perPrincipal = 2)
        val ada = principal("ada")
        val bob = principal("bob")

        List(size = 3) { places.take(ada) } shouldBe listOf(true, true, false)
        List(size = 2) { places.take(bob) } shouldBe listOf(true, false)
        places.leave(ada)
        places.take(bob) shouldBe true
        places.leave(ada)
        places.take(ada) shouldBe true
    }

    test("somebody who calls through an agent is another caller") {
        val places = Places(total = 3, perPrincipal = 1)
        val ada = principal("ada")
        val agent = principal("agent") { actingFor(ada) }

        listOf(ada, agent, ada, agent).map(places::take) shouldBe listOf(true, true, false, false)
    }

    test("callers nobody knows share all places") {
        val places = Places(total = 3, perPrincipal = 1)
        List(size = 4) { places.take(null) } shouldBe listOf(true, true, true, false)
        places.leave(null)
        places.take(null) shouldBe true
    }
})
