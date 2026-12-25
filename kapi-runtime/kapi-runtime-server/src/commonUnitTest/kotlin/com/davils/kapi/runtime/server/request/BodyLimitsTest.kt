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

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.JSON
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.RecordingLogger
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.probing
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.server.testing.ApplicationTestBuilder

private const val BAD_REQUEST: Int = 400

private const val TOO_LARGE: Int = 413

private const val SMALL: Int = 64

private const val FIELD: Int = 16

private const val FIELDS: Int = 2

private const val LARGER: Int = 128

private const val FORM: String = "application/x-www-form-urlencoded"

private val json: String = """{"text":"${"a".repeat(LARGER)}"}"""

private val multipart: String = listOf(
    "--b",
    """Content-Disposition: form-data; name="a"""",
    "",
    "a".repeat(LARGER),
    "--b--",
    "",
).joinToString("\r\n")

private val small: ServerSettingsBuilder.() -> Unit = {
    codecs = codecs {
        maxContentBytes = SMALL
        formLimits = formLimits {
            maxLength = SMALL
            maxFieldLength = FIELD
            maxFields = FIELDS
        }
    }
}

private suspend fun ApplicationTestBuilder.send(type: String, body: String): HttpResponse = client.post(PROBE) {
    header(key = "Content-Type", value = type)
    setBody(body)
}

private fun noted(): Operation = probe { input -> input.body(deserializer = Note.serializer(), isRequired = true) }

class BodyLimitsTest : FunSpec({
    context("a body larger than the codecs read") {
        test("is read as bytes and as parts, which no codec decodes") {
            probing(probe { input -> input.bytes(isRequired = true)?.size }, settings = small) {
                send(type = JSON, body = json).status.value shouldBe OK
            }
            probing(probe { input -> input.parts(isRequired = true)?.size }, settings = small) {
                send(type = "multipart/form-data; boundary=b", body = multipart).status.value shouldBe OK
            }
        }

        test("is refused with 413 when a codec has to decode it") {
            probing(noted(), settings = small) {
                val response = send(type = JSON, body = json)

                response.status.value shouldBe TOO_LARGE
                problemOf(response).code shouldBe ServerCodes.TOO_LARGE
            }
        }
    }

    context("a form") {
        test("beyond one of its limits is refused with 413, not as malformed") {
            probing(noted(), settings = small) {
                listOf(
                    "text=" + "a".repeat(FIELD + 1),
                    "text=a&b=1&c=2",
                ).forEach { form ->
                    val response = send(type = FORM, body = form)

                    response.status.value shouldBe TOO_LARGE
                    problemOf(response).code shouldBe ServerCodes.TOO_LARGE
                }
            }
        }

        test("beyond its whole length is refused with 413 although the codecs read more") {
            val short: ServerSettingsBuilder.() -> Unit = {
                codecs = codecs { formLimits = formLimits { maxLength = FIELD } }
            }
            probing(noted(), settings = short) {
                send(type = FORM, body = "text=" + "a".repeat(FIELD)).status.value shouldBe TOO_LARGE
            }
        }

        test("within its limits is read, and refused with 400 when it is malformed") {
            probing(noted(), settings = small) {
                send(type = FORM, body = "text=a").status.value shouldBe OK
                send(type = FORM, body = "text=%zz").status.value shouldBe BAD_REQUEST
                send(type = FORM, body = "other=a").status.value shouldBe BAD_REQUEST
            }
        }
    }

    context("a server") {
        test("that accepts larger bodies than its codecs read says so when it is installed") {
            val logger = RecordingLogger()
            probing(noted(), settings = {
                small()
                this.logger = logger
            }) { startApplication() }

            val warnings = logger.records.filter { record -> record.level == LogLevel.Warn }
            warnings shouldHaveSize 1
            warnings.single().fields["kapi.limit.content_bytes"] shouldBe SMALL.toString()
        }

        test("with the default limits says nothing") {
            val logger = RecordingLogger()
            probing(noted(), settings = { this.logger = logger }) { startApplication() }

            logger.records.shouldBeEmpty()
        }
    }
})
