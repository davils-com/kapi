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

package com.davils.kapi.runtime.server.webhook

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.crypto
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.krypt.primitive.key.SecretKey
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.io.bytestring.encodeToByteString
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

private const val KEY_ID: String = "sender"

private const val UNAUTHORIZED: Int = 401

private const val TOO_MANY: Int = 429

private const val FAILED: Int = 500

private const val OVERLOADED: Int = 503

private fun hook(handler: suspend () -> Reply): Operation =
    Operation(name = "hook", method = "POST", path = PROBE, isDelivery = true) { handler() }

private suspend fun signedBy(key: SecretKey, tag: String = "first"): List<Pair<String, String>> {
    val created = Clock.System.now().epochSeconds
    val parameters = """("@path");created=$created;keyid="$KEY_ID";tag="$tag""""
    val base = listOf(""""@path": $PROBE""", """"@signature-params": $parameters""").joinToString("\n")
    val signature = crypto.macs.mac(key, base.encodeToByteString())
    return listOf(
        "Signature-Input" to "s=$parameters",
        "Signature" to "s=:${Base64.encode(signature.toByteArray())}:",
    )
}

private suspend fun ApplicationTestBuilder.statusOf(delivery: List<Pair<String, String>>): Int {
    val response = client.post(PROBE) { delivery.forEach { [name, value] -> header(name, value) } }
    if (response.status.value == UNAUTHORIZED) problemOf(response).code shouldBe ServerCodes.UNVERIFIED
    return response.status.value
}

class DeliveryRetryTest : FunSpec({
    val key = crypto.keys.generateSecret()
    val remembering: ServerSettingsBuilder.() -> Unit = {
        verifier = MessageSignatureVerifier(
            keys = { VerificationKey.Shared(key) },
            crypto = crypto,
            policy = signaturePolicy {
                requiredComponents = setOf("@path")
                replays = ReplayGuard.inMemory()
            },
        )
    }

    listOf(TOO_MANY, FAILED, OVERLOADED).forEach { status ->
        test("a delivery answered with $status succeeds on its next attempt and only once") {
            val answers = ArrayDeque(listOf(status, OK))
            val delivery = signedBy(key)

            serve(settings = remembering, routes = { operation(hook { reply(answers.removeFirst()) }) }) {
                List(size = 3) { statusOf(delivery) } shouldBe listOf(status, OK, UNAUTHORIZED)
            }
        }
    }

    test("a delivery whose handler failed succeeds on its next attempt") {
        val failures = ArrayDeque(listOf("the database is away"))
        val delivery = signedBy(key)
        val served = hook {
            failures.removeFirstOrNull()?.let { message -> error(message) }
            reply(OK)
        }

        serve(settings = remembering, routes = { operation(served) }) {
            List(size = 3) { statusOf(delivery) } shouldBe listOf(FAILED, OK, UNAUTHORIZED)
        }
    }

    test("a delivery over the rate limit is not used up") {
        val delivery = signedBy(key, tag = "second")

        serve(
            settings = {
                remembering()
                rateLimit(requests = 1, per = 1.hours)
            },
            routes = { operation(hook { reply(OK) }) },
        ) {
            statusOf(signedBy(key)) shouldBe OK
            List(size = 2) { statusOf(delivery) } shouldBe listOf(TOO_MANY, TOO_MANY)
        }
    }

    test("a delivery that arrives twice at the same time is handled once") {
        val delivery = signedBy(key)
        val refused = CompletableDeferred<Unit>()
        val handled = mutableListOf<String>()
        val served = hook {
            handled += "handled"
            refused.await()
            reply(OK)
        }

        serve(settings = remembering, routes = { operation(served) }) {
            val statuses = coroutineScope {
                List(size = 2) {
                    async {
                        val status = statusOf(delivery)
                        if (status == UNAUTHORIZED) refused.complete(Unit)
                        status
                    }
                }.awaitAll()
            }

            statuses shouldContainExactlyInAnyOrder listOf(OK, UNAUTHORIZED)
        }
        handled.size shouldBe 1
    }
})
