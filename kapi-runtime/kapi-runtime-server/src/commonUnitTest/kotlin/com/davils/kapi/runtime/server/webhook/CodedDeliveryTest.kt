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

import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.crypto
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import com.davils.krypt.core.algorithm.DigestAlgorithm
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.io.encoding.Base64

private const val UNAUTHORIZED: Int = 401

private val event: ByteString = """{"hello":"world"}""".encodeToByteString()

private fun hook(seen: MutableList<String>): Operation =
    Operation(name = "hook", method = "POST", path = PROBE, isDelivery = true) { request ->
        val content = request.input().bytes(isRequired = true)
        seen += content?.decodeToString().orEmpty()
        reply(OK)
    }

private suspend fun digestOf(content: ByteString): String {
    val digest = crypto.digests.digest(content, DigestAlgorithm.Sha256)
    return "sha-256=:${Base64.encode(digest.toByteArray())}:"
}

private suspend fun ApplicationTestBuilder.delivered(coding: ContentCoding, digested: ByteString): Int {
    val digest = digestOf(digested)
    val response = client.post(PROBE) {
        header(key = "Content-Type", value = "application/json")
        header(key = "Content-Encoding", value = coding.token)
        header(key = "Content-Digest", value = digest)
        setBody(coding.encoded(event).toByteArray())
    }
    return response.status.value
}

class CodedDeliveryTest : FunSpec({
    test("a compressed delivery is verified by the digest of the bytes that were transferred") {
        val seen = mutableListOf<String>()

        serve(settings = { verifier = ContentDigestVerifier(crypto) }, routes = { operation(hook(seen)) }) {
            ContentCoding.entries.forEach { coding ->
                delivered(coding, digested = coding.encoded(event)) shouldBe OK
            }
        }

        seen shouldBe ContentCoding.entries.map { event.decodeToString() }
    }

    test("a compressed delivery is verified by the digest of its decoded content as well, and by no other") {
        serve(settings = { verifier = ContentDigestVerifier(crypto) }, routes = { operation(hook(mutableListOf())) }) {
            delivered(ContentCoding.Gzip, digested = event) shouldBe OK
            delivered(ContentCoding.Gzip, digested = "{}".encodeToByteString()) shouldBe UNAUTHORIZED
        }
    }
})
