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

@file:OptIn(InternalAPI::class)

package com.davils.kapi.runtime.server.internal

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.http.HttpRequestCloseHandlerKey
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.testing.runTestApplication
import io.ktor.utils.io.InternalAPI

class DepartureTest : FunSpec({
    test("a call that is left tells its departure and the handler that was set before") {
        val seen = mutableListOf<String>()

        runTestApplication {
            routing {
                get("/") {
                    call.attributes.put(HttpRequestCloseHandlerKey) { seen += "earlier" }
                    val departure = Departure.of(call)
                    Departure.of(call) shouldBeSameInstanceAs departure
                    departure.hasLeft shouldBe false
                    call.attributes[HttpRequestCloseHandlerKey]()
                    seen += "left ${departure.hasLeft}"
                    call.respondText("")
                }
            }

            client.get("/").status shouldBe HttpStatusCode.OK
        }

        seen shouldBe listOf("earlier", "left true")
    }
})
