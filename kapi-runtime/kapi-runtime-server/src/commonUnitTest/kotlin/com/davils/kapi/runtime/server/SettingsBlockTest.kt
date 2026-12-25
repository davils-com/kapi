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

package com.davils.kapi.runtime.server

import com.davils.kapi.runtime.core.codec.codecs
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.server.fixture.JSON
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.probing
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.serialization.json.Json

private const val MOST_BYTES: Int = 20

private const val OK: Int = 200

private const val BAD_REQUEST: Int = 400

private const val TOO_LARGE: Int = 413

private val strict: Json = Json { ignoreUnknownKeys = false }

private suspend fun ApplicationTestBuilder.statusOf(body: String): Int {
    val response = client.post(PROBE) {
        header(key = "Content-Type", value = JSON)
        setBody(body)
    }
    return response.status.value
}

private suspend fun statusesWith(settings: ServerSettingsBuilder.() -> Unit): List<Int> {
    val statuses = mutableListOf<Int>()
    val operation = probe { input ->
        input.body(deserializer = Note.serializer(), isRequired = true, mediaTypes = listOf(MediaRange.Any))
    }
    probing(operation, settings = settings) {
        statuses += statusOf("""{"text":"a"}""")
        statuses += statusOf("""{"text":"a","b":1}""")
        statuses += statusOf("""{"text":"aaaaaaaaaaaaaaaa"}""")
    }
    return statuses
}

class SettingsBlockTest : FunSpec({
    test("the codecs of a server take effect as a block and as an assignment") {
        statusesWith { } shouldBe listOf(OK, OK, OK)
        statusesWith {
            codecs {
                json = strict
                maxContentBytes = MOST_BYTES
            }
        } shouldBe listOf(OK, BAD_REQUEST, TOO_LARGE)
        statusesWith {
            codecs = codecs {
                json = strict
                maxContentBytes = MOST_BYTES
            }
        } shouldBe listOf(OK, BAD_REQUEST, TOO_LARGE)
    }

    test("a later block replaces the codecs of an earlier one") {
        statusesWith {
            codecs { maxContentBytes = 1 }
            codecs { json = strict }
        } shouldBe listOf(OK, BAD_REQUEST, OK)
    }

    test("codecs without a block are the built-in ones") {
        statusesWith { codecs = codecs() } shouldBe listOf(OK, OK, OK)
    }
})
