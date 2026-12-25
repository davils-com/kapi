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
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.crypto
import com.davils.kapi.runtime.server.fixture.onNetty
import com.davils.kapi.runtime.server.fixture.statusOverHttp2
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.webhook.MessageSignatureVerifier
import com.davils.kapi.runtime.server.webhook.VerificationKey
import com.davils.kapi.runtime.server.webhook.signaturePolicy
import com.davils.krypt.primitive.key.SecretKey
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.encodeToByteString
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.io.encoding.Base64
import kotlin.time.Clock

private const val UNAUTHORIZED: Int = 401

private const val NAMED: String = "api.example.com"

private val components: List<String> = listOf("@authority", "@target-uri")

private suspend fun signed(key: SecretKey, authority: String): List<Pair<String, String>> {
    val covered = components.joinToString(" ") { component -> "\"$component\"" }
    val parameters = "($covered);created=${Clock.System.now().epochSeconds};keyid=\"sender\""
    val base = listOf(
        "\"@authority\": $authority",
        "\"@target-uri\": http://$authority$PROBE",
        "\"@signature-params\": $parameters",
    ).joinToString("\n")
    val signature = crypto.macs.mac(key, base.encodeToByteString())
    return listOf(
        "Signature-Input" to "s=$parameters",
        "Signature" to "s=:${Base64.encode(signature.toByteArray())}:",
    )
}

private suspend fun statusOf(
    version: HttpClient.Version,
    port: Int,
    fields: List<Pair<String, String>>,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Int = withContext(dispatcher) {
    val building = HttpClient.newBuilder()
    val http = building.version(version).build()
    http.use { client ->
        val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$PROBE"))
        fields.forEach { [name, value] -> request.header(name, value) }
        val posting = request.POST(HttpRequest.BodyPublishers.noBody()).build()
        val response = client.send(posting, HttpResponse.BodyHandlers.discarding())
        response.version() shouldBe version
        response.statusCode()
    }
}

private suspend fun statusOverHttp2(
    port: Int,
    fields: List<Pair<String, String>>,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Int = withContext(dispatcher) {
    statusOverHttp2(port = port, authority = NAMED, path = PROBE, fields = fields)
}

class NettyAuthorityTest : FunSpec({
    val key = crypto.keys.generateSecret()
    val verifying: ServerSettingsBuilder.() -> Unit = {
        verifier = MessageSignatureVerifier(
            keys = { VerificationKey.Shared(key) },
            crypto = crypto,
            policy = signaturePolicy { requiredComponents = components.toSet() },
        )
    }

    test("the authority and the signatures over it are the same over HTTP/1.1 and HTTP/2") {
        val seen = ConcurrentLinkedQueue<String>()
        val hook = Operation(name = "hook", method = "POST", path = PROBE, isDelivery = true) { request ->
            seen += request.authority
            reply(OK)
        }

        onNetty(routes = { operation(hook) }, settings = verifying) { port ->
            val authority = "127.0.0.1:$port"

            HttpClient.Version.entries.take(2).map { version ->
                statusOf(version, port, signed(key, authority))
            } shouldBe listOf(OK, OK)
            seen.toList() shouldBe listOf(authority, authority)
        }
    }

    test("an authority without a port stays without one, whatever port the server listens on") {
        val seen = ConcurrentLinkedQueue<String>()
        val hook = Operation(name = "hook", method = "POST", path = PROBE, isDelivery = true) { request ->
            seen += request.authority
            reply(OK)
        }

        onNetty(routes = { operation(hook) }, settings = verifying) { port ->
            statusOverHttp2(port, signed(key, NAMED)) shouldBe OK
            statusOverHttp2(port, signed(key, "$NAMED:$port")) shouldBe UNAUTHORIZED
            seen.toList() shouldBe listOf(NAMED)
        }
    }
})
