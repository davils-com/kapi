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

package com.davils.kapi.spec.asyncapi.compatibility

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val KEY: String = $$"{$ref: '#/components/securitySchemes/key'}"

private const val BASIC: String = $$"{$ref: '#/components/securitySchemes/basic'}"

private const val OAUTH: String = $$"{$ref: '#/components/securitySchemes/oauth'}"

private const val SCHEME_CHANGED: String = "security-scheme-changed"

private const val SCHEMES: String = """
    |components:
    |  securitySchemes:
    |    key: {type: httpApiKey, name: X-Key, in: header}
    |    basic: {type: http, scheme: basic}
    |    oauth:
    |      type: oauth2
    |      scopes: [read]
    |      flows:
    |        clientCredentials: {tokenUrl: https://example.com/token, availableScopes: {read: Read, write: Write}}
    |    signOn: {type: openIdConnect, openIdConnectUrl: https://example.com/openid, scopes: [read]}
    |    plainKey: {type: apiKey, in: user}
    |    certificate: {type: X509}
""".trimMargin()

private fun server(security: String, schemes: String = SCHEMES): String = """
    |servers:
    |  broker: {host: broker.example.com, protocol: ws, security: [$security]}
    |$schemes
""".trimMargin()

private fun operation(security: String): String = $$"""
    |channels:
    |  chat: {address: chat}
    |operations:
    |  say:
    |    action: send
    |    channel: {$ref: '#/channels/chat'}
    |    security: [$$security]
    |$$SCHEMES
""".trimMargin()

class SecurityRulesTest : FunSpec({
    context("the alternatives of a server or an operation") {
        test("report one that is added or removed") {
            (server(OAUTH) to server("$OAUTH, $BASIC")).outcome() shouldBe
                listOf("security-requirement-added" to providersBreak)
            (operation("$KEY, $OAUTH") to operation(OAUTH)).outcome() shouldBe
                listOf("security-requirement-removed" to clientsBreak)
            (server("$KEY, $BASIC") to server("$BASIC, $KEY")).rules().shouldBeEmpty()
        }

        test("report one with scopes that is removed, and tell the scopes") {
            val changes = (server("$OAUTH, $BASIC") to server(BASIC)).changes()

            changes.map(::ruleOf) shouldBe listOf("security-requirement-removed")
            changes.single().message shouldContain """"oauth" for the scopes "read""""
        }

        test("report the scopes of OpenID Connect") {
            val signOn = $$"{$ref: '#/components/securitySchemes/signOn'}"
            val wider = SCHEMES.edited("openid, scopes: [read]" to "openid, scopes: [read, write]")

            (server(signOn) to server(security = signOn, schemes = wider)).outcome() shouldBe
                listOf("security-scope-added" to clientsBreak)
        }

        test("are equal to a scheme written in place") {
            (server(KEY) to server("{type: httpApiKey, name: X-Key, in: header}")).rules().shouldBeEmpty()
        }

        test("report scopes that are needed or no longer needed") {
            val wider = SCHEMES.edited("      scopes: [read]" to "      scopes: [read, write]")

            (server(OAUTH) to server(security = OAUTH, schemes = wider)).outcome() shouldBe
                listOf("security-scope-added" to clientsBreak)
            (server(security = OAUTH, schemes = wider) to server(OAUTH)).outcome() shouldBe
                listOf("security-scope-removed" to providersBreak)
        }
    }

    context("the security schemes of the components") {
        test("may go or lead nowhere as long as nothing requires them") {
            val fewer = SCHEMES.edited("    certificate: {type: X509}" to "")
            val lost = SCHEMES.edited("{type: X509}" to $$"{$ref: '#/components/securitySchemes/missing'}")

            (server(KEY) to server(security = KEY, schemes = fewer)).rules().shouldBeEmpty()
            (server(KEY) to server(security = KEY, schemes = lost)).rules().shouldBeEmpty()
            (server(security = KEY, schemes = lost) to server(KEY)).rules().shouldBeEmpty()
        }

        test("break both sides when they carry credentials differently") {
            val changes = listOf(
                "X-Key" to "X-New-Key",
                "{type: httpApiKey, name: X-Key, in: header}" to "{type: http, scheme: basic}",
                "scheme: basic" to "scheme: bearer",
                "com/token" to "com/oauth/token",
                "com/openid" to "org/openid",
                "in: user" to "in: password",
                "type: X509" to "type: plain",
            )

            changes.forEach { change ->
                val before = server(KEY)
                (before to server(security = KEY, schemes = SCHEMES.edited(change))).outcome() shouldBe
                    listOf(SCHEME_CHANGED to bothBreak)
            }
        }
    }
})
