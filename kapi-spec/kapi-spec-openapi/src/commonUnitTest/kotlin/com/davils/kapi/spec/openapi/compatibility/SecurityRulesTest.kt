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

package com.davils.kapi.spec.openapi.compatibility

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val SECURITY_SCHEMES: String = """
    |components:
    |  securitySchemes:
    |    key: {type: apiKey, name: X-Key, in: header}
    |    bearer: {type: http, scheme: bearer}
    |    oauth:
    |      type: oauth2
    |      flows:
    |        clientCredentials:
    |          tokenUrl: https://example.com/token
    |          scopes: {read: Read, write: Write}
    |    oidc: {type: openIdConnect, openIdConnectUrl: https://example.com/.well-known/openid-configuration}
    |    tls: {type: mutualTLS}
""".trimMargin()

private const val METADATA: String = """type: oauth2
      oauth2MetadataUrl: https://a.example"""

private const val NEW_KEY: String = "x-key: {type: apiKey, name: X-Other"

private const val KEYED: String = "[{key: []}]"

private const val SCOPE_ADDED: String = "security-scope-added"

private const val SCOPE_REMOVED: String = "security-scope-removed"

private const val SCHEME_CHANGED: String = "security-scheme-changed"

private const val REMOVED: String = "security-requirement-removed"

private const val ADDED: String = "security-requirement-added"

private fun secured(security: String, components: String = SECURITY_SCHEMES): String = """
    |paths:
    |  /pets:
    |    get:
    |      security: $security
    |      responses:
    |        '200': {description: OK}
""".trimMargin() + "\n" + components

class SecurityRulesTest : FunSpec({
    context("the security of an operation") {
        test("that is added breaks clients and that is removed breaks providers") {
            (secured("[]") to secured(KEYED)).rules() shouldBe listOf("security-added")
            (secured(KEYED) to secured("[{}]")).rules() shouldBe listOf("security-removed")
        }

        test("reports removed and added alternatives") {
            (secured("[{key: []}, {bearer: []}]") to secured("[{key: []}, {tls: []}]")).rules() shouldBe
                listOf(REMOVED, ADDED)
            (secured("[{key: [], bearer: []}]") to secured("[{bearer: [], key: []}]")).rules().shouldBeEmpty()
        }

        test("reports needed and dropped scopes") {
            val read = secured("[{oauth: [read]}]")
            (read to secured("[{oauth: [read, write]}]")).rules() shouldBe listOf(SCOPE_ADDED)
            (secured("[{oauth: [read, write]}]") to secured("[{oauth: [write]}]")).rules() shouldBe
                listOf(SCOPE_REMOVED)
        }
    }

    context("alternatives that name the same scheme") {
        val admin = "{oauth: [admin]}"
        val read = "{oauth: [read]}"
        val write = "{oauth: [write]}"
        val both = secured("[$read, $write]")

        test("report one that is added in any order") {
            val before = secured("[$admin]")

            (before to secured("[$read, $admin]")).outcome() shouldBe listOf(ADDED to providersBreak)
            (before to secured("[$admin, $read]")).outcome() shouldBe listOf(ADDED to providersBreak)
        }

        test("report one that is removed") {
            (both to secured("[$write]")).outcome() shouldBe listOf(REMOVED to clientsBreak)
            (both to secured("[$write, $read]")).rules().shouldBeEmpty()
        }

        test("report every one when several change") {
            val rules = (both to secured("[$admin]")).rules()

            rules shouldBe listOf(REMOVED, REMOVED, ADDED)
        }

        test("report scopes that move from one scheme to another") {
            val before = secured("[{oauth: [read], oidc: [write]}]")
            val after = secured("[{oauth: [write], oidc: [read]}]")

            (before to after).rules().toSet() shouldBe setOf(SCOPE_ADDED, SCOPE_REMOVED)
        }

        test("are reported beside an anonymous caller") {
            (secured("[{}, {key: []}]") to secured("[{}, {tls: []}]")).rules() shouldBe listOf(REMOVED, ADDED)
        }
    }

    context("schemes named by their URI") {
        test("are those of the components they lead to") {
            val named = secured("[{oauth: [read]}]")
            val referred = secured("[{'#/components/securitySchemes/oauth': [read]}]")
            val scoped = secured("[{'#/components/securitySchemes/oauth': [read, write]}]")

            (named to referred).rules32().shouldBeEmpty()
            (named to scoped).rules32() shouldBe listOf(SCOPE_ADDED)
        }

        test("are not those of the components when they lie in another document or lead nowhere") {
            val named = secured(KEYED)
            val foreign = secured("[{'other.yaml#/components/securitySchemes/key': []}]")

            (foreign to foreign).rules32().shouldBeEmpty()
            (named to foreign).rules32() shouldBe listOf(REMOVED, ADDED)
            (named to secured("[{'#/x-key': []}]")).rules32() shouldBe listOf(REMOVED, ADDED)
        }

        test("are replaced when the scheme elsewhere in the document carries credentials differently") {
            val before = secured("[{'#/x-key': []}]") + "\nx-key: {type: apiKey, name: X-Key, in: header}"
            val after = before.replace(oldValue = "x-key: {type: apiKey, name: X-Key", newValue = NEW_KEY)

            (before to before).rules32().shouldBeEmpty()
            (before to after).rules32() shouldBe listOf(REMOVED, ADDED)
        }
    }

    context("the security schemes of the components") {
        test("report another address of the metadata") {
            val before = SECURITY_SCHEMES.replace(oldValue = "type: oauth2", newValue = METADATA)
            val after = before.replace(oldValue = "a.example", newValue = "b.example")

            val old = secured(security = "[]", components = before)
            val new = secured(security = "[]", components = after)
            (old to new).rules32() shouldBe listOf(SCHEME_CHANGED)
        }

        test("break both sides when they carry credentials differently") {
            val renamed = SECURITY_SCHEMES.replace(oldValue = "name: X-Key", newValue = "name: X-Api-Key")
            val basic = renamed.replace(oldValue = "scheme: bearer", newValue = "scheme: basic")
            val moved = basic.replace(oldValue = "com/token", newValue = "com/oauth/token")
            val changed = moved.replace(oldValue = "example.com/.well-known", newValue = "example.org/.well-known")

            val rules = (secured("[]") to secured(security = "[]", components = changed)).rules()

            rules shouldBe List(SCHEMES) { SCHEME_CHANGED }
            val described = SECURITY_SCHEMES.replace(oldValue = "Read", newValue = "Read all")
            (secured("[]") to secured(security = "[]", components = described)).rules().shouldBeEmpty()
        }
    }
})

private const val SCHEMES: Int = 4
