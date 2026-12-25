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

private const val SEND: String = "send"

private const val RECEIVE: String = "receive"

private const val ID: String = "{type: object, required: [id], properties: {id: {type: string}}}"

private const val LOOSE: String = "{type: object, properties: {id: {type: string}}}"

private const val NUMBER: String = "{type: object, required: [id], properties: {id: {type: integer}}}"

private const val DESCRIBED: String = "{payload: $ID}"

private const val LISTED: String = $$"""
    |    messages:
    |      - {$ref: '#/channels/orders/messages/order'}
""".trimMargin()

private const val REPLY: String = $$"""
    |    reply:
    |      channel: {$ref: '#/channels/answers'}
""".trimMargin()

private const val ANSWERS: String = "#/channels/answers"

private const val OTHERS: String = "#/channels/others"

private const val ADDRESS_CHANGED: String = "reply-address-changed"

private const val TYPE_CHANGED: String = "type-changed"

private const val ACCEPTS: String = "accepts"

private const val OPTIONAL: String = "property-optional"

private const val MESSAGE_REMOVED: String = "message-removed"

private const val BOTH_VALUES: String = "[x, y]"

private const val ONE_VALUE: String = "[x]"

private const val VALUES: String = "enum: [x, y]"

private const val PARAMETER: String = "channel-parameter-changed"

private const val INCOMPLETE: String = "incomplete"

private const val SERVED: String = """
    |servers:
    |  s: {host: s.example.com, protocol: ws, variables: {v: {enum: [x, y]}}}
    |  t: {host: t.example.com, protocol: ws}
    |channels:
""".trimMargin()

private const val PARAMETERS: String = """
    |channels:
    |  a: {address: 'a/{id}', parameters: {id: {enum: [x, y]}}}
""".trimMargin()

private const val ORDER: String = "      order: {payload: $ID}"

private const val PAID: String = "      paid: {payload: $ID}"

private const val CHANNELS: String = """
    |channels:
    |  orders:
    |    address: orders
    |    messages:
    |$ORDER
    |  answers:
    |    address: answers
    |    messages:
    |$PAID
    |  others:
    |    messages:
    |      paid: {name: other, payload: $ID}
""".trimMargin()

private fun document(action: String, operation: String = "", channels: String = CHANNELS): String {
    val head = listOf(channels, "operations:", "  ordering:", "    action: $action")
    val lines = head + $$"    channel: {$ref: '#/channels/orders'}" + operation
    return lines.joinToString("\n")
}

private fun ordering(message: String, action: String): String =
    document(action = action, channels = CHANNELS.edited(ORDER to "      order: $message"))

private fun answering(message: String, action: String): String =
    document(action = action, operation = REPLY, channels = CHANNELS.edited(PAID to "      paid: $message"))

class TrafficRulesTest : FunSpec({
    context("an operation that names no messages") {
        test("carries all messages of its channel") {
            val implicit = document(SEND)
            val listed = document(action = SEND, operation = LISTED)

            (implicit to listed).rules().shouldBeEmpty()
            (listed to implicit).rules().shouldBeEmpty()
        }

        test("reports a message that changes, comes or goes") {
            val before = document(SEND)
            val both = CHANNELS.edited(ORDER to "$ORDER\n      other: {payload: true}")

            (before to ordering(message = "{payload: $NUMBER}", action = SEND)).outcome() shouldBe
                listOf(TYPE_CHANGED to bothBreak)
            (before to document(SEND, channels = both)).outcome() shouldBe listOf("message-added" to clientsBreak)
            (document(RECEIVE, channels = both) to document(RECEIVE)).outcome() shouldBe
                listOf(MESSAGE_REMOVED to clientsBreak)
        }
    }

    context("the headers of a trait") {
        test("are compared beside the headers of the message itself") {
            val headers = "headers: {type: object, properties: {tenant: {type: string}}}"
            val message = "{payload: true, $headers, traits: [{headers: $LOOSE}]}"
            val before = ordering(message, RECEIVE)

            (before to before.edited(LOOSE to ID)).outcome() shouldBe listOf("property-required" to clientsBreak)
        }
    }

    context("a payload or headers on one side only") {
        test("are compared with a schema that accepts everything") {
            val bare = "{name: order}"
            val headed = "{name: order, headers: $ID}"

            val sent = ordering(message = bare, action = SEND)
            val received = ordering(message = bare, action = RECEIVE)
            val receivedWithHeaders = ordering(message = headed, action = RECEIVE)

            (ordering(message = DESCRIBED, action = SEND) to sent).outcome() shouldBe listOf(ACCEPTS to clientsBreak)
            (received to ordering(message = DESCRIBED, action = RECEIVE)).outcome() shouldBe
                listOf(ACCEPTS to clientsBreak)
            (received to receivedWithHeaders).outcome() shouldBe listOf(ACCEPTS to clientsBreak)
            (receivedWithHeaders to received).outcome() shouldBe listOf(ACCEPTS to providersBreak)
            (sent to ordering(message = "{payload: true}", action = SEND)).rules().shouldBeEmpty()
        }
    }

    context("the reply of an operation") {
        test("is compared against the direction of the operation") {
            val loose = "{payload: $LOOSE}"
            val received = answering(message = DESCRIBED, action = RECEIVE)
            val sent = answering(message = DESCRIBED, action = SEND)

            (received to answering(message = loose, action = RECEIVE)).outcome() shouldBe
                listOf(OPTIONAL to clientsBreak)
            (sent to answering(message = loose, action = SEND)).outcome() shouldBe listOf(OPTIONAL to providersBreak)
            (sent to sent).rules().shouldBeEmpty()
        }

        test("reports that it comes or goes") {
            val answered = document(action = RECEIVE, operation = REPLY)
            val asking = document(action = SEND, operation = REPLY)

            (answered to document(RECEIVE)).outcome() shouldBe listOf("reply-removed" to clientsBreak)
            (document(RECEIVE) to answered).outcome() shouldBe listOf("reply-added" to providersBreak)
            (asking to document(SEND)).outcome() shouldBe listOf("reply-removed" to providersBreak)
            (document(SEND) to asking).outcome() shouldBe listOf("reply-added" to clientsBreak)
        }

        test("reports another channel and another address") {
            val answered = document(action = RECEIVE, operation = REPLY)
            val moved = answered.edited(ANSWERS to OTHERS)
            val address = $$"      address: {location: '$message.header#/replyTo'}"
            val addressed = listOf(answered, address).joinToString("\n")

            (answered to moved).outcome() shouldBe listOf("reply-channel-changed" to bothBreak)
            (answered to addressed).outcome() shouldBe listOf(ADDRESS_CHANGED to bothBreak)
        }

        test("without a channel stays on the channel of its operation") {
            val silent = document(action = RECEIVE, operation = "    reply: {}")
            val same = document(action = RECEIVE, operation = REPLY.edited(ANSWERS to "#/channels/orders"))
            val located = $$"    reply: {address: {location: '$message.header#/a'}}"
            val addressed = document(action = RECEIVE, operation = located)
            val other = addressed.edited("header#/a" to "header#/b")

            (silent to same).rules().shouldBeEmpty()
            (same to silent).rules().shouldBeEmpty()
            (addressed to addressed).rules().shouldBeEmpty()
            (addressed to other).outcome() shouldBe listOf(ADDRESS_CHANGED to bothBreak)
            (addressed to silent).outcome() shouldBe listOf(ADDRESS_CHANGED to bothBreak)
        }

        test("reports a channel, an address and a reply that lead nowhere") {
            val answered = document(action = RECEIVE, operation = REPLY)
            val lost = document(action = RECEIVE, operation = REPLY.edited(ANSWERS to "#/channels/missing"))
            val lostAddress = $$"    reply: {address: {$ref: '#/components/replyAddresses/missing'}}"
            val lostReply = $$"    reply: {$ref: '#/components/replies/missing'}"
            val unaddressed = document(action = RECEIVE, operation = lostAddress)
            val unanswered = document(action = RECEIVE, operation = lostReply)

            (lost to lost).rules() shouldBe listOf(INCOMPLETE)
            (unaddressed to unaddressed).rules() shouldBe listOf(INCOMPLETE)
            (unanswered to answered).rules() shouldBe listOf(INCOMPLETE)
            (answered to unanswered).rules() shouldBe listOf(INCOMPLETE)
        }
    }

    context("a payload that leads nowhere") {
        test("is reported and not taken for one that accepts everything") {
            val described = ordering(message = DESCRIBED, action = SEND)
            val lost = ordering(message = $$"{payload: {$ref: '#/components/schemas/missing'}}", action = SEND)

            (described to lost).rules() shouldBe listOf(INCOMPLETE)
            (lost to described).rules() shouldBe listOf(INCOMPLETE)
        }
    }

    context("a payload with a discriminator") {
        test("needs no components") {
            val before = ordering(message = "{payload: {type: object, discriminator: kind}}", action = SEND)
            val after = before.edited("type: object, discriminator" to "type: string, discriminator")

            (before to before).rules().shouldBeEmpty()
            (before to after).rules() shouldBe listOf(TYPE_CHANGED)
        }
    }

    context("channels") {
        test("that lead nowhere are reported") {
            val lost = $$"channels: {orders: {$ref: '#/components/channels/missing'}}"
            val found = "channels: {orders: {address: orders, messages: {order: {payload: $ID}}}}"

            (found to lost).rules() shouldBe listOf(INCOMPLETE)
            (lost to found).rules() shouldBe listOf(INCOMPLETE)
        }

        test("report a parameter that takes other values or comes from another place") {
            val shifted = PARAMETERS.edited(BOTH_VALUES to "[y, z]")
            val free = PARAMETERS.edited(VALUES to "")
            val located = PARAMETERS.edited(BOTH_VALUES to $$"[x, y], location: '$message.header#/id'")

            (PARAMETERS to shifted).outcome() shouldBe listOf(PARAMETER to bothBreak)
            (PARAMETERS to free).outcome() shouldBe listOf(PARAMETER to providersBreak)
            (free to PARAMETERS).outcome() shouldBe listOf(PARAMETER to clientsBreak)
            (PARAMETERS to located).outcome() shouldBe listOf(PARAMETER to bothBreak)
            (located to located).rules().shouldBeEmpty()
        }

        test("report a parameter that comes, goes or leads nowhere") {
            val full = PARAMETERS.edited(BOTH_VALUES to $$"[x, y], default: x, location: '$message.header#/id'")
            val none = PARAMETERS.edited("{id: {$VALUES}}" to "{}")
            val lost = PARAMETERS.edited(VALUES to $$"$ref: '#/components/parameters/missing'")

            (full to none).outcome() shouldBe
                listOf(PARAMETER to providersBreak, PARAMETER to bothBreak, PARAMETER to bothBreak)
            (none to full).outcome() shouldBe
                listOf(PARAMETER to clientsBreak, PARAMETER to bothBreak, PARAMETER to bothBreak)
            (lost to lost).rules() shouldBe listOf(INCOMPLETE)
        }

        test("without an address are told apart by their names") {
            val nowhere = CHANNELS.edited("    address: orders\n" to "").edited("    address: answers\n" to "")
            val before = document(SEND, channels = nowhere)
            val after = before.edited("#/channels/orders" to OTHERS)

            (before to after).rules().first() shouldBe "operation-channel-changed"
        }

        test("no operation uses are compared for both sides") {
            val typed = CHANNELS.edited(ORDER to "      order: {payload: $NUMBER}")
            val loose = CHANNELS.edited(ORDER to "      order: {payload: $LOOSE}")
            val less = CHANNELS.edited("$ORDER\n" to "")

            (CHANNELS to CHANNELS).rules().shouldBeEmpty()
            (CHANNELS to typed).rules().toSet() shouldBe setOf(TYPE_CHANGED)
            (CHANNELS to loose).outcome() shouldBe
                listOf(OPTIONAL to providersBreak, OPTIONAL to clientsBreak)
            (CHANNELS to less).outcome() shouldBe listOf(MESSAGE_REMOVED to bothBreak)
        }

        test("report the values of their parameters and their servers") {
            val one = PARAMETERS.edited(BOTH_VALUES to ONE_VALUE)
            val defaulted = PARAMETERS.edited(BOTH_VALUES to "[x, y], default: x")
            val everywhere = listOf(SERVED, "  a: {address: a}").joinToString("\n")
            val single = listOf(SERVED, $$"  a: {address: a, servers: [{$ref: '#/servers/s'}]}").joinToString("\n")
            val narrow = everywhere.edited(BOTH_VALUES to ONE_VALUE)

            (PARAMETERS to one).outcome() shouldBe listOf(PARAMETER to clientsBreak)
            (one to PARAMETERS).outcome() shouldBe listOf(PARAMETER to providersBreak)
            (PARAMETERS to defaulted).outcome() shouldBe listOf(PARAMETER to bothBreak)
            (everywhere to narrow).outcome() shouldBe listOf("server-variable-changed" to clientsBreak)
            (everywhere to single).outcome() shouldBe listOf("channel-server-removed" to clientsBreak)
            (single to everywhere).outcome() shouldBe listOf("channel-server-added" to noneBreaks)
        }

        test("report the values of a variable of their servers that comes, goes or leads nowhere") {
            val variable = "server-variable-changed"
            val served = listOf(SERVED, "  a: {address: a}").joinToString("\n")
            val none = served.edited("{v: {$VALUES}}" to "{}")
            val wider = served.edited(BOTH_VALUES to "[x, y, z]")
            val lost = served.edited(VALUES to $$"$ref: '#/components/serverVariables/missing'")

            (served to none).outcome() shouldBe listOf(variable to noneBreaks)
            (none to served).outcome() shouldBe listOf(variable to clientsBreak)
            (served to wider).outcome() shouldBe listOf(variable to noneBreaks)
            (lost to lost).rules() shouldBe listOf(INCOMPLETE)
        }

        test("report another place of the correlation id") {
            val before = ordering(message = $$"{correlationId: {location: '$message.header#/id'}}", action = SEND)
            val after = ordering(message = $$"{correlationId: {location: '$message.header#/key'}}", action = SEND)

            (before to after).outcome() shouldBe listOf("message-correlation-changed" to bothBreak)
        }
    }
})
