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

package com.davils.kapi.codegen.core.asyncapi

import com.davils.kapi.codegen.core.Codegen
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.spec.asyncapi.AsyncApi
import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.asyncapi.Reading
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val REF: String = $$"$ref"

private const val ROOM: String = "{$REF: '#/channels/room'}"

private const val TEXT: String = "a: {payload: {type: string}}"

private const val GONE: String = "a: {$REF: '#/components/messages/none'}"

private const val ANSWERED: String = "b: {payload: {type: object, required: [id], properties: {id: {type: string}}}, " +
    $$"correlationId: {location: '$message.payload#/id'}}"

private const val ASK: String = "ask: {action: receive, channel: $ROOM, " +
    "messages: [{$REF: '#/channels/room/messages/a'}], " +
    "reply: {channel: $ROOM, messages: [{$REF: '#/channels/room/messages/b'}]}}"

private const val TALK: String = "talk: {action: receive, channel: $ROOM, " +
    "messages: [{$REF: '#/channels/room/messages/c'}, {$REF: '#/channels/room/messages/d'}]}"

private const val CORRELATION: String = "com/example/p/channel/PRoomCorrelation.kt"

private val spoken: String = listOf("c", "d").joinToString { kind ->
    "$kind: {payload: {type: object, required: [kind], properties: {kind: {const: $kind}}}}"
}

private const val PLAIN: String = "{address: /room, messages: {$TEXT}}"

private const val SERVERS: String = "{local: {host: localhost, protocol: ws}}"

private const val NOWHERE: String = "#/components/schemas/None"

private const val LOOP: String = "#/components/schemas/Loop"

private fun asked(parameter: String): String {
    val query = "{type: object, properties: {a: $parameter}}"
    return room("{address: /room, messages: {$TEXT}, bindings: {ws: {query: $query}}}")
}

private fun document(channels: String, operations: String = "{send: {action: send, channel: $ROOM}}"): String = listOf(
    "asyncapi: 3.0.0",
    "info: {title: T, version: '1'}",
    "defaultContentType: application/json",
    "servers: $SERVERS",
    "channels: $channels",
    "operations: $operations",
).joinToString(separator = "\n")

private fun room(channel: String): String = "{room: $channel}"

private suspend fun partialOf(text: String): Document {
    val reading = AsyncApi.reader().read(Source.Text(text, DocumentUri("file:///specs/p.yaml")))
    val invalid = reading as? Reading.Invalid
    val read = reading as? Reading.Read
    return invalid?.partial ?: read?.document.shouldNotBeNull()
}

private suspend fun generationOf(text: String): Generation {
    val generator = Codegen.asyncApi {
        packageName = "com.example.p"
        apiName = "P"
        artifacts = setOf(Artifact.Models, Artifact.Client, Artifact.Server)
    }
    return generator.generate(partialOf(text))
}

private val partials: Map<String, Pair<String, List<ViolationCode>>> = mapOf(
    "an operation on a channel that is missing" to (
        document(channels = room(PLAIN), operations = "{send: {action: send, channel: {$REF: '#/channels/none'}}}") to
            listOf(GenerationCodes.CHANNEL_SKIPPED, GenerationCodes.OPERATION_CHANNEL)
        ),
    "an operation that is missing" to (
        document(channels = room(PLAIN), operations = "{send: {$REF: '#/components/operations/none'}}") to
            listOf(GenerationCodes.CHANNEL_SKIPPED)
        ),
    "a channel that is missing" to (document("{room: {$REF: '#/components/channels/none'}}") to emptyList()),
    "a message that is missing" to (
        document(room("{address: /room, messages: {a: {$REF: '#/components/messages/none'}}}")) to emptyList()
        ),
    "a payload that is missing" to (
        document(room("{address: /room, messages: {a: {payload: {$REF: '#/components/schemas/none'}}}}")) to
            listOf(GenerationCodes.REFERENCE_UNSUPPORTED)
        ),
    "a parameter that is missing" to (
        document(room("{address: '/rooms/{id}', messages: {$TEXT}, parameters: {id: {$REF: '#/none'}}}")) to
            emptyList()
        ),
    "a server that is missing" to (
        document(room("{address: /room, messages: {$TEXT}, servers: [{$REF: '#/servers/none'}]}")) to emptyList()
        ),
    "a correlation id that is missing" to (
        document(room("{address: /room, messages: {a: {payload: {type: string}, correlationId: {$REF: '#/n'}}}}")) to
            listOf(GenerationCodes.CORRELATION_UNSUPPORTED)
        ),
    "a reply on a channel that is missing" to (
        document(
            channels = room(PLAIN),
            operations = "{ask: {action: receive, channel: $ROOM, reply: {channel: {$REF: '#/channels/n'}}}}",
        ) to
            listOf(GenerationCodes.REPLY_CHANNEL)
        ),
    "an operation without a channel" to (
        document(room(PLAIN), operations = "{send: {action: send}}") to
            listOf(GenerationCodes.CHANNEL_SKIPPED, GenerationCodes.OPERATION_CHANNEL)
        ),
    "a security scheme that is missing" to (
        listOf(
            "asyncapi: 3.0.0",
            "info: {title: T, version: '1'}",
            "servers: {local: {host: localhost, protocol: ws, security: [{$REF: '#/components/securitySchemes/n'}]}}",
            "channels: ${room(PLAIN)}",
            "operations: {send: {action: send, channel: $ROOM}}",
        ).joinToString(separator = "\n") to
            listOf(GenerationCodes.SECURITY_UNSUPPORTED, GenerationCodes.CONTENT_TYPE_ASSUMED)
        ),
    "a parameter of the handshake that is missing where nothing declares components" to (
        document(asked("{$REF: '$NOWHERE'}")) to
            listOf(GenerationCodes.HANDSHAKE_UNSUPPORTED)
        ),
    "a parameter of the handshake that leads back to itself" to (
        document(asked("{$REF: '$LOOP'}")) +
            "\ncomponents: {schemas: {Loop: {$REF: '$LOOP'}}}" to listOf(GenerationCodes.HANDSHAKE_UNSUPPORTED)
        ),
    "a reply that has no messages at all" to (
        document(
            channels = room("{address: /room}"),
            operations = "{ask: {action: receive, channel: $ROOM, reply: {channel: $ROOM}}}",
        ) to listOf(GenerationCodes.REPLY_UNPAIRED)
        ),
    "a handshake whose query is missing" to (
        document(room("{address: /room, messages: {$TEXT}, bindings: {ws: {query: {$REF: '#/none'}}}}")) to
            listOf(GenerationCodes.HANDSHAKE_UNSUPPORTED)
        ),
)

class PartialDocumentTest : FunSpec({
    context("the partial document of a reading that failed") {
        partials.forEach { [name, case] ->
            val [text, codes] = case

            test("with $name is generated without a failure and reports the gap where it is") {
                val generation = generationOf(text)

                generation.diagnostics.map(Diagnostic::code) shouldBe codes
                generation.diagnostics.forEach { diagnostic -> diagnostic.location.shouldNotBeNull() }
            }
        }
    }

    context("a request whose message is missing") {
        listOf(
            "alone" to document(room("{address: /room, messages: {$GONE, $ANSWERED}}"), operations = "{$ASK}"),
            "beside others that travel its way" to document(
                channels = room("{address: /room, messages: {$GONE, $ANSWERED, $spoken}}"),
                operations = "{$ASK, $TALK}",
            ),
        ).forEach { [how, text] ->
            test("has no correlation id to read, while its reply keeps its own: $how") {
                val generated = generationOf(text).shouldBeInstanceOf<Generation.Generated>()
                val correlation = generated.files.single { file -> file.path == CORRELATION }.content

                generated.diagnostics.shouldBeEmpty()
                correlation shouldContain "fun clientRequestId(element: JsonElement): String? = null"
                correlation shouldContain "fun serverReplyId(element: JsonElement): String? = " +
                    "idAt(element, listOf(\"id\"))"
                correlation shouldNotContain "tagOf"
            }
        }

        test("reads no correlation id at all when the reply is missing too") {
            val text = document(
                channels = room("{address: /room, messages: {$GONE}}"),
                operations = "{${ASK.replace(oldValue = "messages/b", newValue = "messages/a")}}",
            )
            val generated = generationOf(text).shouldBeInstanceOf<Generation.Generated>()
            val correlation = generated.files.single { file -> file.path == CORRELATION }.content

            correlation shouldContain "fun serverReplyId(element: JsonElement): String? = null"
            correlation shouldNotContain "idAt"
        }
    }
})
