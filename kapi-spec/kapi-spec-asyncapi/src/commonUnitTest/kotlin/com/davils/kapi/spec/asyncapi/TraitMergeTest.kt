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

package com.davils.kapi.spec.asyncapi

import com.davils.kapi.spec.asyncapi.fixture.document
import com.davils.kapi.spec.asyncapi.fixture.parts
import com.davils.kapi.spec.asyncapi.fixture.readable
import com.davils.kapi.spec.asyncapi.fixture.readingOf
import com.davils.kapi.spec.asyncapi.model.binding.MessageBindings
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.asyncapi.model.operation.Operation
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.value.ExtensionName
import com.davils.kapi.spec.core.value.Value
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val TRAIT: String = "From the trait"

private const val OWN: String = "Its own"

private const val FIELDS: Int = 3

private const val DOCUMENT: String =
    $$"""
        |channels:
        |  chat:
        |    address: chat
        |operations:
        |  bare:
        |    action: send
        |    channel:
        |      $ref: '#/channels/chat'
        |    traits:
        |      - $ref: '#/components/operationTraits/full'
        |  rich:
        |    action: send
        |    channel:
        |      $ref: '#/channels/chat'
        |    title: Its own
        |    summary: Its own
        |    description: Its own
        |    security:
        |      - type: plain
        |    tags:
        |      - name: own
        |    externalDocs:
        |      url: https://example.com/own
        |    bindings:
        |      ws: {}
        |    traits:
        |      - $ref: '#/components/operationTraits/full'
        |  empty:
        |    action: receive
        |    channel:
        |      $ref: '#/channels/chat'
        |components:
        |  operationTraits:
        |    full:
        |      title: From the trait
        |      summary: From the trait
        |      description: From the trait
        |      security:
        |        - type: gssapi
        |      tags:
        |        - name: trait
        |      externalDocs:
        |        url: https://example.com/trait
        |      bindings:
        |        kafka: {}
        |  messageTraits:
        |    full:
        |      headers:
        |        type: object
        |      correlationId:
        |        location: $message.header#/trait
        |      contentType: text/plain
        |      name: trait
        |      title: From the trait
        |      summary: From the trait
        |      description: From the trait
        |      tags:
        |        - name: trait
        |      externalDocs:
        |        url: https://example.com/trait
        |      bindings:
        |        kafka: {}
        |      examples:
        |        - payload: trait
        |  messages:
        |    Empty: {}
        |    Bare:
        |      traits:
        |        - $ref: '#/components/messageTraits/full'
        |    Rich:
        |      headers:
        |        type: object
        |        properties: {}
        |      correlationId:
        |        location: $message.header#/own
        |      contentType: application/json
        |      name: own
        |      title: Its own
        |      summary: Its own
        |      description: Its own
        |      tags:
        |        - name: own
        |      externalDocs:
        |        url: https://example.com/own
        |      bindings:
        |        ws: {}
        |      examples:
        |        - payload: own
        |      traits:
        |        - $ref: '#/components/messageTraits/full'
    """.trimMargin()

private fun Document.operation(name: String): Operation = effective(
    resolve(operations.getValue(name)).shouldNotBeNull(),
)

private fun Document.message(name: String): Message = effective(
    resolve(parts().messages.getValue(name)).shouldNotBeNull(),
)

private const val TEXT: String = """"string""""

private const val TRACE: String = "trace"

private const val MINIMUM: String = "minLength"

private const val PROPERTIES: String = "properties"

private const val TYPE: String = "type"

private const val KAFKA: String = "kafka"

private const val MERGED: String = $$"""
    |channels: {}
    |components:
    |  schemas:
    |    Shared: {type: object, properties: {shared: {type: string}}, x-a: {one: 1}}
    |  messageTraits:
    |    first:
    |      x-meta: {owner: first, list: [1], first: true}
    |      headers: {type: object, required: [first], properties: {trace: {type: string, minLength: 1}}}
    |      externalDocs: {url: https://example.com/first, description: First}
    |      bindings: {kafka: {key: {type: string}, bindingVersion: 0.4.0}}
    |    second:
    |      x-meta: {owner: second, list: [2]}
    |      headers: {type: object, properties: {trace: {maxLength: 9}}}
    |  messages:
    |    Own:
    |      x-meta: {owner: own}
    |      headers: {type: object, properties: {tenant: {type: string}}}
    |      externalDocs: {url: https://example.com/own}
    |      bindings: {kafka: {bindingVersion: 0.5.0}, amqp: {}}
    |      traits: [{$ref: '#/components/messageTraits/first'}, {$ref: '#/components/messageTraits/second'}]
    |    Referring:
    |      headers: {$ref: '#/components/schemas/Shared'}
    |      traits: [{$ref: '#/components/messageTraits/first'}]
    |    Closed:
    |      headers: false
    |      traits: [{$ref: '#/components/messageTraits/first'}]
""".trimMargin()

private fun Document.headersOf(name: String): Value {
    val headers = message(name).headers.shouldNotBeNull()
    return resolve(headers).shouldNotBeNull().definition
}

private fun Value.text(vararg path: String): String =
    path.fold(this) { value, name -> (value as Value.Mapping)[name].shouldNotBeNull() }.toString()

private const val SPARSE: String = $$"""
    |channels: {chat: {}}
    |operations:
    |  quiet:
    |    action: send
    |    channel: {$ref: '#/channels/chat'}
    |    bindings: {kafka: {}}
    |    traits: [{bindings: {amqp: {}}}]
    |  loud:
    |    action: send
    |    channel: {$ref: '#/channels/chat'}
    |    bindings: {kafka: {}}
    |    traits: [{bindings: {ws: {}}}]
    |components:
    |  messageTraits:
    |    full:
    |      x-meta: {owner: 5, place: {$ref: '#/x-place'}, kind: {a: 1}}
    |      headers: {schemaFormat: application/vnd.apache.avro;version=1.9.0, schema: {type: record}}
    |      externalDocs: {url: https://example.com/trait}
    |      correlationId: {location: $message.header#/trait}
    |  messages:
    |    Own:
    |      x-meta: {owner: {b: 1}, place: {b: 1}, kind: {$ref: '#/x-kind'}}
    |      headers: {type: object}
    |      externalDocs: {description: Its own}
    |      correlationId: {description: Its own}
    |      traits: [{$ref: '#/components/messageTraits/full'}]
    |    Bare:
    |      externalDocs: {url: https://example.com/own}
    |      correlationId: {location: $message.header#/own}
    |      traits: [{$ref: '#/components/messageTraits/full'}]
    |    Lost:
    |      externalDocs: {$ref: '#/components/externalDocs/missing'}
    |      traits: [{$ref: '#/components/messageTraits/full'}, {externalDocs: {url: https://example.com/second}}]
""".trimMargin()

private suspend fun sparse(): Document = readingOf(SPARSE).readable()

class TraitMergeTest : FunSpec({
    context("an operation") {
        test("without fields of its own takes every field of its trait") {
            val read = readingOf(DOCUMENT).document()
            val bare = read.operation("bare")

            listOf(bare.title, bare.summary, bare.description) shouldBe List(FIELDS) { TRAIT }
            bare.security.size shouldBe 1
            bare.tags.size shouldBe 1
            bare.externalDocs.shouldNotBeNull()
            bare.bindings.shouldNotBeNull()
        }

        test("with fields of its own keeps them") {
            val read = readingOf(DOCUMENT).document()
            val rich = read.operation("rich")
            val bindings = read.resolve(rich.bindings.shouldNotBeNull()).shouldNotBeNull()
            val declared = read.resolve(read.operations.getValue("rich")).shouldNotBeNull()

            listOf(rich.title, rich.summary, rich.description) shouldBe List(FIELDS) { OWN }
            rich.security shouldBe declared.security
            rich.tags shouldBe declared.tags
            rich.externalDocs shouldBe declared.externalDocs
            bindings.protocols.keys shouldBe setOf(KAFKA)
            bindings.hasWebSocket shouldBe true
        }
    }

    context("an object without traits") {
        test("stays empty where it declares nothing") {
            val read = readingOf(DOCUMENT).document()
            val operation = read.operation("empty")
            val message = read.message("Empty")

            listOf(operation.title, operation.summary, operation.description) shouldBe List(FIELDS) { null }
            listOf(message.name, message.contentType, message.title) shouldBe List(FIELDS) { null }
            message.headers shouldBe null
        }
    }

    context("a message") {
        test("without fields of its own takes every field of its trait") {
            val read = readingOf(DOCUMENT).document()
            val bare = read.message("Bare")

            listOf(bare.title, bare.summary, bare.description) shouldBe List(FIELDS) { TRAIT }
            bare.name shouldBe "trait"
            bare.contentType shouldBe "text/plain"
            bare.headers.shouldNotBeNull()
            bare.correlationId.shouldNotBeNull()
            bare.tags.size shouldBe 1
            bare.externalDocs.shouldNotBeNull()
            bare.bindings.shouldNotBeNull()
            bare.examples.size shouldBe 1
        }

        test("with fields of its own keeps them") {
            val read = readingOf(DOCUMENT).document()
            val rich = read.message("Rich")
            val bindings = read.resolve(rich.bindings.shouldNotBeNull()).shouldNotBeNull()
            val declared = read.resolve(read.parts().messages.getValue("Rich")).shouldNotBeNull()

            listOf(rich.title, rich.summary, rich.description) shouldBe List(FIELDS) { OWN }
            rich.name shouldBe "own"
            rich.contentType shouldBe "application/json"
            rich.headers shouldBe declared.headers
            rich.correlationId shouldBe declared.correlationId
            rich.tags shouldBe declared.tags
            rich.externalDocs shouldBe declared.externalDocs
            bindings.protocols.keys shouldBe setOf(KAFKA)
            bindings.hasWebSocket shouldBe true
            rich.examples shouldBe declared.examples
        }
    }

    context("objects of a message and its traits") {
        test("are merged field by field, the own fields over the last trait over the first") {
            val read = readingOf(MERGED).document()
            val headers = read.headersOf("Own")

            headers.text(PROPERTIES, "tenant", TYPE) shouldBe TEXT
            headers.text(PROPERTIES, TRACE, MINIMUM) shouldBe "1"
            headers.text(PROPERTIES, TRACE, "maxLength") shouldBe "9"
            headers.text("required") shouldBe """["first"]"""
            val docs = read.message("Own").externalDocs.shouldNotBeNull()
            val merged = read.resolve(docs).shouldNotBeNull()
            merged.description shouldBe "First"
            merged.url shouldBe "https://example.com/own"
        }

        test("merge their bindings and extensions, but take a list as a whole") {
            val read = readingOf(MERGED).document()
            val own = read.message("Own")
            val bindings = own.bindings.shouldBeInstanceOf<Referable.Inline<MessageBindings>>()
            val kafka = bindings.value.protocols.getValue(KAFKA)
            val meta = own.extensions[ExtensionName("x-meta")].shouldNotBeNull()

            bindings.value.protocols.keys shouldContainExactlyInAnyOrder listOf(KAFKA, "amqp")
            kafka.text("bindingVersion") shouldBe """"0.5.0""""
            kafka.text("key", TYPE) shouldBe TEXT
            meta.text("owner") shouldBe """"own""""
            meta.text("list") shouldBe "[2]"
            meta.text("first") shouldBe "true"
        }

        test("merge headers behind a reference and leave the component as it is") {
            val read = readingOf(MERGED).document()
            val declared = read.parts().schemas.getValue("Shared")
            val shared = read.resolve(declared).shouldNotBeNull()
            val merged = read.headersOf("Referring").shouldBeInstanceOf<Value.Mapping>()

            merged.text(PROPERTIES, "shared", TYPE) shouldBe TEXT
            merged.text(PROPERTIES, TRACE, MINIMUM) shouldBe "1"
            merged.location shouldNotBe shared.definition.location
            shared.definition.shouldBeInstanceOf<Value.Mapping>()["required"] shouldBe null
        }

        test("take from a trait only what their own object leaves out") {
            val read = sparse()
            val [own, bare] = listOf("Own", "Bare").map { name -> read.message(name) }
            val ownDocs = read.resolve(own.externalDocs.shouldNotBeNull()).shouldNotBeNull()
            val ownId = read.resolve(own.correlationId.shouldNotBeNull()).shouldNotBeNull()
            val bareDocs = read.resolve(bare.externalDocs.shouldNotBeNull()).shouldNotBeNull()
            val bareId = read.resolve(bare.correlationId.shouldNotBeNull()).shouldNotBeNull()

            (ownDocs.description to ownDocs.url) shouldBe (OWN to "https://example.com/trait")
            (ownId.description to ownId.expression) shouldBe (OWN to $$"$message.header#/trait")
            (bareDocs.description to bareDocs.url) shouldBe (null to "https://example.com/own")
            (bareId.description to bareId.expression) shouldBe (null to $$"$message.header#/own")
        }

        test("keep a value that a trait writes in another shape or as a reference") {
            val extensions = sparse().message("Own").extensions
            val meta = extensions[ExtensionName("x-meta")].shouldNotBeNull()

            meta.text("owner", "b") shouldBe "1"
            meta.text("place", "b") shouldBe "1"
            meta.text("kind", $$"$ref") shouldBe """"#/x-kind""""
        }

        test("keep headers of their own whose trait has them in another schema format") {
            val read = sparse()
            val declared = read.resolve(read.parts().messages.getValue("Own")).shouldNotBeNull()

            read.message("Own").headers shouldBe declared.headers
        }

        test("keep a reference of their own that leads nowhere") {
            val read = sparse()
            val declared = read.resolve(read.parts().messages.getValue("Lost")).shouldNotBeNull()

            read.message("Lost").externalDocs shouldBe declared.externalDocs
        }

        test("have a WebSocket binding when the operation or its trait has one") {
            val read = sparse()
            val [quiet, loud] = listOf("quiet", "loud").map { name ->
                read.resolve(read.operation(name).bindings.shouldNotBeNull()).shouldNotBeNull()
            }

            quiet.hasWebSocket shouldBe false
            quiet.protocols.keys shouldBe setOf(KAFKA, "amqp")
            loud.hasWebSocket shouldBe true
        }

        test("keep a boolean schema as it is") {
            val read = readingOf(MERGED).document()

            read.headersOf("Closed") shouldBe Value.Flag(false)
        }
    }
})
