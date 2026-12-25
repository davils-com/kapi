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

package com.davils.kapi.runtime.core.parameter

import com.davils.kapi.runtime.core.parameter.fixture.BLUE
import com.davils.kapi.runtime.core.parameter.fixture.format
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private val foreign: List<String> = listOf("_tracking=100%", "promo=%u20AC", "city=K%F6ln")

private val joined: ParameterFormat = format(ParameterStyle.Form)

private val exploded: ParameterFormat = format(ParameterStyle.Form, isExploded = true)

private val fields: Set<String> = setOf("R", "G")

class ForeignCookieTest : FunSpec({
    foreign.forEach { cookie ->
        test("reads a text, a list and an object next to $cookie") {
            joined.readCookie("$cookie; color=$BLUE", ParameterShape.Text) shouldBe
                ParameterReading.Present(ParameterValue.Text(BLUE))
            joined.readCookie("color=a,b; $cookie", ParameterShape.Items) shouldBe
                ParameterReading.Present(ParameterValue.Items(listOf("a", "b")))
            exploded.readCookie("R=1; $cookie; G=2", ParameterShape.Fields, fields) shouldBe
                ParameterReading.Present(ParameterValue.Fields(mapOf("R" to "1", "G" to "2")))
        }

        test("finds nothing when only $cookie was sent") {
            joined.readCookie(cookie, ParameterShape.Text) shouldBe ParameterReading.Absent
            exploded.readCookie(cookie, ParameterShape.Items) shouldBe ParameterReading.Absent
            exploded.readCookie(cookie, ParameterShape.Fields, fields) shouldBe ParameterReading.Absent
        }
    }

    listOf("100%", "%u20AC", "K%F6ln").forEach { value ->
        test("refuses $value as a value of the parameter itself") {
            joined.readCookie("color=$value", ParameterShape.Text) shouldBe ParameterReading.Malformed
            joined.readCookie("color=a,$value", ParameterShape.Items) shouldBe ParameterReading.Malformed
            exploded.readCookie("R=1; G=$value", ParameterShape.Fields, fields) shouldBe ParameterReading.Malformed
        }
    }
})
