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
import io.kotest.matchers.shouldBe

private const val PROTOCOL: String = "    protocol: ws"

private const val ADDRESS: String = "    address: echo"

private const val INCOMPLETE: String = "incomplete"

private const val REFERENCES: Int = 4

private const val MOVED: String = "server-address-changed"

private const val DANGLING: String = $$"""
    |servers:
    |  broker: {$ref: '#/components/servers/Missing'}
    |channels:
    |  chat: {$ref: '#/components/channels/Missing'}
    |operations:
    |  say:
    |    action: send
    |    channel: {$ref: '#/channels/Missing'}
    |    messages:
    |      - {$ref: '#/channels/chat/messages/Missing'}
    |  hear:
    |    action: receive
""".trimMargin()

private const val BINDINGS: String = """
    |    bindings:
    |      mqtt: {clientId: kapi}
""".trimMargin()

private const val SECURED: String = """
    |    security:
    |      - {type: userPassword}
""".trimMargin()

class EdgeComparisonTest : FunSpec({
    context("a pair of documents") {
        test("that refer to what they do not hold report every reference they cannot follow") {
            val changed = DANGLING.edited("action: receive" to "action: send")

            (DANGLING to DANGLING).rules() shouldBe List(REFERENCES) { INCOMPLETE }
            (DANGLING to changed).rules().filterNot(INCOMPLETE::equals) shouldBe listOf("operation-action-changed")
        }

        test("report a reference that leads to an object of another kind") {
            val wrong = BASE.edited($$"      $ref: '#/channels/chat'" to $$"      $ref: '#/components/messages/Said'")

            (wrong to wrong).rules() shouldBe listOf(INCOMPLETE)
        }

        test("report every part of the address of a server") {
            val versioned = BASE.edited(PROTOCOL to "$PROTOCOL\n    protocolVersion: '13'")
            val secure = BASE.edited(PROTOCOL to "    protocol: wss")
            val rooted = BASE.edited(PROTOCOL to "$PROTOCOL\n    pathname: /chat")

            (BASE to versioned).rules() shouldBe listOf(MOVED)
            (BASE to secure).rules() shouldBe listOf(MOVED)
            (BASE to rooted).rules() shouldBe listOf(MOVED)
        }

        test("report bindings and security that change on both sides") {
            val bound = BASE.edited(PROTOCOL to PROTOCOL + "\n" + BINDINGS)
            val rebound = bound.edited("clientId: kapi" to "clientId: other")
            val withSecurity = BASE.edited(PROTOCOL to PROTOCOL + "\n" + SECURED)
            val otherSecurity = withSecurity.edited("userPassword" to "X509")

            (bound to rebound).rules() shouldBe listOf("server-bindings-changed")
            (bound to BASE).rules() shouldBe listOf("server-bindings-changed")
            (withSecurity to otherSecurity).rules() shouldBe
                listOf("security-requirement-removed", "security-requirement-added")
        }

        test("report a channel that loses its address and a payload that is removed") {
            val unaddressed = BASE.edited(ADDRESS to "    title: Echo")
            val leaving = BASE.edited("messages/said'\n" to "messages/left'\n")
            val bare = leaving.edited("      payload: {type: string}" to "      name: left")

            (BASE to unaddressed).rules() shouldBe listOf("channel-address-changed")
            (leaving to bare).rules() shouldBe listOf("accepts")
        }
    }
})
