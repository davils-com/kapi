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

package com.davils.kapi.mcp.client.internal.listening

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class AudienceTest : FunSpec({
    test("a confirmation that comes too late does not count") {
        val heard = Heard(asked = Wish.NONE, granted = Wish.NONE)
        val time = TestTimeSource()
        val [first, second] = List(2) {
            time += 1.seconds
            time.markNow()
        }
        val audience = Audience(generation = 2)
        audience.hearing(generation = 1, heard = heard, now = first) shouldBe audience
        val hearing = audience.hearing(generation = 2, heard = heard, now = first)
        hearing shouldBe audience.copy(heard = heard, since = first)
        hearing.hearing(generation = 2, heard = heard, now = second) shouldBe hearing
    }
})
