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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.event.ConnectionTopics
import com.davils.kapi.mcp.client.fixture.ADDRESS
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.fixture.SERVER
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.internal.FailureTexts
import com.davils.kapi.mcp.client.internal.FailureTypes
import com.davils.kapi.mcp.client.login.LoginSettings
import com.davils.kapi.mcp.client.login.LoginSettingsBuilder
import com.davils.kapi.mcp.client.login.SavedLogin
import com.davils.kapi.mcp.client.pin.DefinitionReviewer
import com.davils.kapi.mcp.client.pin.Pin
import com.davils.kapi.mcp.client.pin.PinBook
import com.davils.kapi.mcp.client.pin.PinSettings
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kontinuity.retry.RetryConfig
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val LONG: Int = 300

private const val KEY: String = "key"

private fun failures(): List<RemoteFailure> = listOf(
    RemoteFailure.Unreachable("cut"),
    RemoteFailure.SecretMissing(KEY),
    RemoteFailure.LoginRequired(setOf("a", "b")),
    RemoteFailure.Forbidden(setOf("a")),
    RemoteFailure.Rejected(status = 500),
    RemoteFailure.Refused(code = 1, message = "no", data = JsonPrimitive(1)),
    RemoteFailure.Malformed("bad"),
    RemoteFailure.NotOffered("tool"),
    RemoteFailure.Blocked("tool"),
    RemoteFailure.TimedOut,
    RemoteFailure.Closed,
    RemoteFailure.Unanswered,
    RemoteFailure.Cancelled,
    RemoteFailure.Unsupported,
)

private fun codesOf(block: () -> Any): List<ViolationCode> {
    val failure = shouldThrow<ValidationException> { block() }
    return failure.report.violations.map { violation -> violation.code }
}

private fun lineCodes(configure: ConnectionSettingsBuilder.() -> Unit): List<ViolationCode> =
    codesOf { connection(Program { null }, SERVER, configure) }

private fun httpCodes(server: RemoteServer, configure: ConnectionSettingsBuilder.() -> Unit = {}): List<ViolationCode> =
    HttpClient(MockEngine { respondOk() }) { followRedirects = false }.use { http ->
        codesOf { connection(http, server, configure) }
    }

private fun serverOf(headers: Map<String, String> = emptyMap(), secrets: Map<String, String> = emptyMap()) =
    remoteServer(SERVER) { endpoint = RemoteEndpoint.Http(ADDRESS, headers, secrets) }

private fun loginOf(address: String = ADDRESS): SavedLogin = SavedLogin(
    address = address,
    resource = ADDRESS,
    issuer = "https://login.example.com",
    client = RegisteredClient("c"),
    refreshToken = Secret("hidden"),
)

class ValuesTest : FunSpec({
    test("failures are values and say what happened") {
        failures().forEachIndexed { index, failure ->
            failure shouldBe failures()[index]
            failure.hashCode() shouldBe failures()[index].hashCode()
            failures().count { other -> other == failure } shouldBe 1
        }
        failures().map(RemoteFailure::toString) shouldBe listOf(
            "Unreachable(cut)",
            "SecretMissing(\"key\")",
            "LoginRequired(a b)",
            "Forbidden(a)",
            "Rejected(500)",
            "Refused(1)",
            "Malformed(bad)",
            "NotOffered(\"tool\")",
            "Blocked(\"tool\")",
            "TimedOut",
            "Closed",
            "Unanswered",
            "Cancelled",
            "Unsupported",
        )
    }

    test("a model reads one sentence for every failure") {
        val texts = failures().map { failure -> FailureTexts.of(SERVER, failure) }
        texts.toSet().size shouldBe failures().size
        texts.forEach { text -> text shouldContain "notes " }
        FailureTexts.of(SERVER, RemoteFailure.Refused(code = 1, message = "no")) shouldBe "notes refused: no"
    }

    test("an exception names the failure") {
        val exception = RemoteFailureException(RemoteFailure.TimedOut)
        exception.failure shouldBe RemoteFailure.TimedOut
        exception.message.orEmpty() shouldContain "TimedOut"
        FailureTypes.of(object : RuntimeException() {}) shouldBe "Throwable"
    }

    test("pins and logins are values that show no secret") {
        val pin = Pin(
            kind = DefinitionKind.Tool,
            name = "echo",
            fingerprint = "sha256-a",
            definition = objectOf("{}"),
        )
        val book = PinBook(setOf(DefinitionKind.Tool), listOf(pin))
        book shouldBe PinBook(setOf(DefinitionKind.Tool), listOf(pin))
        book.hashCode() shouldBe PinBook(setOf(DefinitionKind.Tool), listOf(pin)).hashCode()
        book shouldNotBe PinBook(emptySet(), listOf(pin))
        pin shouldBe Pin(kind = pin.kind, name = pin.name, fingerprint = pin.fingerprint, definition = pin.definition)
        RemoteFailure.Rejected(status = 500) shouldNotBe RemoteFailure.Rejected(status = 501)
        book shouldNotBe PinBook(setOf(DefinitionKind.Tool), emptyList())
        book.toString() shouldBe "PinBook(1 pins)"
        pin.toString() shouldBe "Pin(Tool, \"echo\", sha256-a)"
        listOf<Any>(book, pin, loginOf()).forEach { value -> (value == "other") shouldBe false }
        loginOf() shouldBe loginOf()
        loginOf().hashCode() shouldBe loginOf().hashCode()
        loginOf() shouldNotBe loginOf("https://other.example.com")
        loginOf().toString() shouldNotContain "hidden"
    }

    test("the settings have a default for everything") {
        val connection = Program { null }.connected()
        val settings = connection.settings
        settings.toString() shouldBe "ConnectionSettings(\"notes\", Automatic, isTrusted=false)"
        settings.limits.toString() shouldContain "entries=1000"
        settings.pins.toString() shouldContain "FirstUse"
        settings.pins.kinds shouldBe PinSettings.DEFAULT_KINDS
        val unset = listOf(settings.login, settings.secrets, settings.events, settings.clientTitle)
        unset.filterNotNull() shouldBe emptyList()
        ConnectionTopics.EVENTS.toString() shouldContain "kapi.mcp.connection"
    }

    test("settings that cannot work are refused") {
        lineCodes { timeout = Duration.ZERO } shouldBe listOf(ViolationCode.OUT_OF_RANGE)
        lineCodes { probeTimeout = 61.seconds } shouldBe listOf(ViolationCode.OUT_OF_RANGE)
        lineCodes { openTimeout = 61.seconds } shouldBe listOf(ViolationCode.OUT_OF_RANGE)
        lineCodes { clientTitle = "x".repeat(LONG) } shouldBe listOf(ViolationCode.TOO_LONG)
        lineCodes { clientName = " " } shouldBe listOf(ViolationCode.REQUIRED)
        lineCodes { limits { maxPages = 0 } } shouldBe listOf(ViolationCode.OUT_OF_RANGE)
        lineCodes { limits { maxRepeats = RetryConfig.HARD_ATTEMPTS } } shouldBe listOf(ViolationCode.OUT_OF_RANGE)
        lineCodes { login {} } shouldBe listOf(ConnectionViolationCodes.GRANT_MISSING)
        lineCodes {
            login {
                grant = Grant.ClientCredentials
                timeout = Duration.ZERO
            }
        } shouldBe listOf(ViolationCode.OUT_OF_RANGE)
        lineCodes {
            login { grant = Grant.ClientCredentials }
            secrets = SecretSource { null }
        } shouldBe List(2) { ConnectionViolationCodes.HTTP_ONLY }
    }

    test("a description of a server that cannot work is refused") {
        val login: LoginSettingsBuilder.() -> Unit = { grant = Grant.ClientCredentials }
        val process = remoteServer(SERVER) { endpoint = RemoteEndpoint.Process("/usr/bin/notes") }
        httpCodes(process) shouldBe listOf(ConnectionViolationCodes.ENDPOINT_UNSUPPORTED)
        listOf("Mcp-Method", "Mcp-Param-Region", "Accept").forEach { name ->
            httpCodes(serverOf(headers = mapOf(name to "x"))) shouldBe listOf(ConnectionViolationCodes.HEADER_RESERVED)
        }
        httpCodes(serverOf(headers = mapOf("Authorization" to "x"))) { login(login) } shouldBe
            listOf(ConnectionViolationCodes.HEADER_RESERVED)
        httpCodes(serverOf(secrets = mapOf("X-Key" to KEY))) shouldBe listOf(ConnectionViolationCodes.SECRETS_MISSING)
    }

    test("everything about a connection can be set") {
        val connection = Program { null }.connected {
            clientVersion = "1.4.0"
            closeTimeout = 1.seconds
            codecs = Codecs.Default
            context = EmptyCoroutineContext
            limits {
                maxRepeats = RetryConfig.HARD_ATTEMPTS - 1
                maxResumptions = 0
                maxListLength = 1
                maxKeptLength = 0
                maxLogLength = 0
            }
            pins { reviewer = DefinitionReviewer { emptyList() } }
        }
        connection.settings.clientVersion shouldBe "1.4.0"
        connection.settings.closeTimeout shouldBe 1.seconds
        connection.settings.limits.maxRepeats shouldBe RetryConfig.HARD_ATTEMPTS - 1
        connection.settings.pins.toString() shouldContain "hasReviewer=true"
    }

    test("a header for the login may be set where the connection does not log in") {
        val server = serverOf(headers = mapOf("Authorization" to "Basic x"))
        HttpClient(MockEngine { respondOk() }) { followRedirects = false }.use { http ->
            connection(http, server).settings.name shouldBe SERVER
        }
    }

    test("a login says which grant it uses") {
        val builder = LoginSettingsBuilder()
        builder.isNative = false
        builder.destinations = DestinationPolicy.Default
        LoginSettings(builder).toString() shouldBe "LoginSettings(none)"
        builder.grant = Grant.ClientCredentials
        builder.build().toString() shouldBe "LoginSettings(client_credentials)"
    }
})
