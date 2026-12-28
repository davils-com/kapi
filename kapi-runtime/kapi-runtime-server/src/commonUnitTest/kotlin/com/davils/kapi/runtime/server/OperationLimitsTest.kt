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

import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody

private const val LARGE: String = "importArchive"

private const val OTHER: String = "addNote"

private const val SMALL_UPLOAD: Long = 64

private const val LARGE_UPLOAD: Long = 256

private const val BETWEEN: Int = 128

private const val BEYOND: Int = 257

private const val TOO_LARGE: Int = 413

private fun uploading(name: String): Operation =
    Operation(name = name, method = "POST", path = "$PROBE/$name") { request ->
        val input = request.input()
        input.upload(isRequired = true)?.read { }
        input.refused().takeUnless { input.isValid } ?: reply(OK) { text(name) }
    }

private fun limitsOf(configure: ServerLimitsBuilder.() -> Unit): ServerLimits {
    val builder = ServerLimitsBuilder()
    builder.configure()
    return builder.build()
}

class OperationLimitsTest : FunSpec({
    context("the limits of one operation") {
        test("raise its upload and leave every other one refused with 413") {
            serve(
                settings = {
                    limits {
                        operation(LARGE) { maxUploadBytes = LARGE_UPLOAD }
                        maxUploadBytes = SMALL_UPLOAD
                    }
                },
                routes = {
                    operation(uploading(LARGE))
                    operation(uploading(OTHER))
                },
            ) {
                val sent = suspend { name: String, size: Int ->
                    client.post("$PROBE/$name") {
                        header(key = "Content-Type", value = "application/octet-stream")
                        setBody(ByteArray(size))
                    }
                }
                sent(LARGE, BETWEEN).status.value shouldBe OK
                sent(LARGE, BEYOND).status.value shouldBe TOO_LARGE
                val refused = sent(OTHER, BETWEEN)
                refused.status.value shouldBe TOO_LARGE
                problemOf(refused).code shouldBe ServerCodes.TOO_LARGE
            }
        }

        test("start with those of the server, wherever it sets them") {
            val limits = limitsOf {
                operation(LARGE) { maxQueryLength = 1 }
                maxHeaders = 2
                maxConcurrentRequests = 3
            }
            val own = limits.of(LARGE)
            limits.operations shouldBe mapOf(LARGE to own)
            limits.of(OTHER) shouldBe limits
            val expected = limits.toString().replace(oldValue = "queryLength=8192", newValue = "queryLength=1")
            own.toString() shouldBe expected.replace(oldValue = "operations=[$LARGE]", newValue = "operations=[]")
        }

        test("are checked as those of the server are, and name the operation") {
            val refused = shouldThrow<ValidationException> { limitsOf { operation(LARGE) { maxUploadBytes = 0 } } }
            refused.message shouldContain LARGE
        }

        test("are set once, for a name, and hold no further operation") {
            shouldThrow<IllegalArgumentException> { limitsOf { operation(" ") { } } }
            val twice = shouldThrow<ValidationException> {
                limitsOf {
                    operation(LARGE) { }
                    operation(LARGE) { }
                }
            }
            twice.message shouldContain LARGE
            shouldThrow<IllegalStateException> { limitsOf { operation(LARGE) { operation(OTHER) { } } } }
        }
    }
})
