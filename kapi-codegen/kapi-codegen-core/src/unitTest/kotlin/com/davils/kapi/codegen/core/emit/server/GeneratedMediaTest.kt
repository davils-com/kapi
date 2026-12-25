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

class GeneratedMediaTest : FunSpec({
    test("a media range and a list of media types are served and sent as the media type that is named") {
        val played = ServedScenarios.run(ServedScenario("media")) as? List<*>

        played.orEmpty() shouldBe listOf(
            "AB as image/png",
            "AB as application/pdf",
            "AB",
            "uploaded 2 as image/png",
            "unexpected 415",
            "imported 2 as application/octet-stream",
            "imported 2 as application/pdf",
            "imported null as null",
            "a as application/merge-patch+json",
            "unexpected 415",
            "a image/png [image/gif] n",
        )
    }
})
