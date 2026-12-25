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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.probing
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

private const val COOKIE: String = "Cookie"

private val strings: ParameterType<String> = ParameterType(String.serializer(), isQuoted = true)

private fun format(style: ParameterStyle, isExploded: Boolean = false): ParameterFormat =
    ParameterFormat(name = "ids", style = style, isExploded = isExploded)

private suspend fun items(format: ParameterFormat, place: Place, query: String = "", cookie: String? = null): String {
    var answer = ""
    val operation = probe { input ->
        val items = input.items(place = place, format = format, type = strings, isRequired = false)
        items?.joinToString("") { item -> "<$item>" }
    }
    probing(operation) {
        val response = client.post("$PROBE?$query") { cookie?.let { value -> header(COOKIE, value) } }
        answer = response.bodyAsText()
    }
    return answer
}

class ParameterWireTest : FunSpec({
    context("a list in the query") {
        test("is split before it is decoded, so an encoded comma stays in its item") {
            items(format(ParameterStyle.Form), Place.Query, query = "ids=a%2Cb,c+d") shouldBe "<a,b><c d>"
        }

        test("keeps its one empty item") {
            items(format(ParameterStyle.Form), Place.Query, query = "ids=") shouldBe "<>"
        }

        test("is delimited by an encoded pipe") {
            items(format(ParameterStyle.PipeDelimited), Place.Query, query = "&&ids=a%7Cb") shouldBe "<a><b>"
        }
    }

    test("an object in the query keeps the delimiters in its values") {
        val filter = ParameterFormat(name = "filter", style = ParameterStyle.Form, isExploded = false)
        val texts = MapSerializer(String.serializer(), String.serializer())
        val operation = probe { input ->
            input.fields(place = Place.Query, format = filter, deserializer = texts, isRequired = true)
        }

        probing(operation) {
            val answer = client.post("$PROBE?filter=name,x%2Ctenant%2Cother,tenant,acme")

            answer.bodyAsText() shouldBe "{name=x,tenant,other, tenant=acme}"
        }
    }

    context("a cookie") {
        test("is read next to one of another application that is no percent-encoded UTF-8") {
            val exploded = format(ParameterStyle.Form, isExploded = true)

            listOf("_tracking=100%", "promo=%u20AC", "city=K%F6ln").forEach { foreign ->
                items(exploded, Place.Cookie, cookie = "ids=a%20b; $foreign") shouldBe "<a b>"
                items(exploded, Place.Cookie, cookie = foreign) shouldBe "null"
            }
        }

        test("is refused when its own value is no percent-encoded UTF-8") {
            items(format(ParameterStyle.Form), Place.Cookie, cookie = "ids=100%") shouldContain "cookie.ids"
        }
    }
})
