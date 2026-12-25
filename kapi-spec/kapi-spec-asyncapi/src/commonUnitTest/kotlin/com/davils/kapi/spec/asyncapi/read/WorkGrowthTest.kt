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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.asyncapi.read

import com.davils.kaml.core.Yaml
import com.davils.kaml.core.YamlParseResult
import com.davils.kapi.spec.asyncapi.AsyncApi
import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.asyncapi.TraitMerge
import com.davils.kapi.spec.asyncapi.Version
import com.davils.kapi.spec.asyncapi.VersionFamily
import com.davils.kapi.spec.asyncapi.compatibility.ruleOf
import com.davils.kapi.spec.asyncapi.diagnostic.Findings
import com.davils.kapi.spec.asyncapi.fixture.apiUri
import com.davils.kapi.spec.asyncapi.fixture.codes
import com.davils.kapi.spec.asyncapi.fixture.configuration
import com.davils.kapi.spec.asyncapi.fixture.head
import com.davils.kapi.spec.asyncapi.fixture.readable
import com.davils.kapi.spec.asyncapi.fixture.reading
import com.davils.kapi.spec.asyncapi.fixture.yamlOf
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.asyncapi.resolve
import com.davils.kapi.spec.asyncapi.validation.OperationRules
import com.davils.kapi.spec.asyncapi.validation.RuleScope
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.core.source.SourceDocument
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.io.bytestring.ByteString

private const val FEW: Int = 20

private const val MANY: Int = 300

private const val NAMED_PER_OPERATION: Int = 10

private const val MESSAGES: Int = 30

private const val COMPARED: Long = 2_000L

private const val AMPLE: Long = 1_000_000L

private const val GROWTH: Long = 3L

private const val DEPTHS: Int = 8

private const val INCOMPLETE: String = "incomplete"

private const val STRAY: String = $$"{$ref: '#/x-stray'}"

private fun each(size: Int, line: (Int) -> String): List<String> = List(size, line)

private fun declaredMessages(size: Int): List<String> = buildList {
    addAll(head)
    add("x-stray: {}")
    add("channels:")
    add("  c:")
    add("    messages:")
    addAll(each(size) { index -> "      m$index: {}" })
    add("operations:")
}

private fun manyOperations(size: Int): List<String> {
    val named = List(NAMED_PER_OPERATION) { STRAY }
    val operations = each(size / NAMED_PER_OPERATION) { index -> "  o$index: ${sending(named)}" }
    return declaredMessages(size) + operations
}

private fun oneOperation(size: Int): List<String> = declaredMessages(size) + "  o: ${sending(List(size) { STRAY })}"

private fun sending(named: List<String>): String =
    $$"{action: send, channel: {$ref: '#/channels/c'}, messages: $$named}"

private fun traitsWith(size: Int, field: (Int) -> String): List<String> = buildList {
    addAll(head)
    add("channels:")
    add("  c:")
    add("    messages:")
    addAll(each(size) { index -> $$"      m$$index: {traits: [{$ref: '#/components/messageTraits/T'}]}" })
    add("components:")
    add("  messageTraits:")
    add("    T: {${each(size, field).joinToString()}}")
}

private fun extended(size: Int): List<String> = traitsWith(size) { index -> "x-$index: 1" }

private fun tagged(size: Int): List<String> = traitsWith(size) { index ->
    val opening = "tags: [".takeIf { index == 0 }.orEmpty()
    val closing = "]".takeIf { index == size - 1 }.orEmpty()
    "$opening{name: t$index}$closing"
}

private fun loadedOf(lines: List<String>): LoadedDocument {
    val text = yamlOf(lines)
    val parsed = Yaml.Default.parse(text).shouldBeInstanceOf<YamlParseResult.Parsed>()
    val root = parsed.stream.single.shouldNotBeNull()
    return LoadedDocument(text, root.root, SourceDocument(apiUri, text.length, ByteString()))
}

private fun stepsOf(work: (WorkBudget) -> Unit): Long {
    val budget = WorkBudget(AMPLE)
    work(budget)
    return AMPLE - budget.remaining
}

private suspend fun ruleSteps(lines: List<String>): Long {
    val document = reading(lines).readable()
    val loaded = loadedOf(lines)
    val findings = Findings(configuration().severities, configuration().limits.maximumDiagnostics)
    val budget = WorkBudget(AMPLE)
    val scope = RuleScope(
        document = document,
        findings = findings,
        documents = listOf(loaded),
        budget = budget,
    )
    scope.elements.shouldNotBeEmpty()
    val available = budget.remaining
    OperationRules.check(scope)
    return available - budget.remaining
}

private suspend fun copiedFields(lines: List<String>): Long {
    val document = reading(lines).readable()
    var copied = 0L
    val merge = TraitMerge(document) { count -> copied += count }
    messagesOf(document).forEach(merge::message)
    return copied
}

private fun messagesOf(document: Document): List<Message> {
    val channel = document.channels["c"]?.let { referable -> document.resolve(referable) }.shouldNotBeNull()
    return channel.messages.values.mapNotNull { referable -> document.resolve(referable) }
}

private suspend fun comparedRules(lines: List<String>): List<String> {
    val document = reading(lines).readable()
    val comparison = AsyncApi.compare(baseline = document, candidate = document) {
        limits { maximumNodes = COMPARED }
    }
    return comparison.changes.map(::ruleOf)
}

private fun cursorOf(document: LoadedDocument, budget: WorkBudget): Cursor {
    val configuration = configuration()
    val scope = ReadScope(
        configuration = configuration,
        family = VersionFamily.V30,
        findings = Findings(configuration.severities, configuration.limits.maximumDiagnostics),
        budget = budget,
    )
    return Cursor(scope = scope, document = document, place = Place.ROOT, node = document.root)
}

private fun readingSteps(depth: Int): Long {
    val deep = "{type: array, items: ".repeat(depth) + "{}" + "}".repeat(depth)
    val document = loadedOf(head + "components: {schemas: {Deep: $deep}}")
    return stepsOf { budget -> DocumentReader.fill(cursorOf(document, budget), Version.Latest) }
}

class WorkGrowthTest : FunSpec({
    context("the steps of the messages operations name by the messages of their channel") {
        mapOf("OperationRules" to ::manyOperations, "ChannelMessages" to ::oneOperation).forEach { [name, lines] ->
            test("grow with their product in $name") {
                ruleSteps(lines(2 * FEW)) shouldBeGreaterThan GROWTH * ruleSteps(lines(FEW))
            }

            test("end the reading in $name") {
                val few = reading(lines(FEW)) { limits { maximumAliasExpansion = 1 } }
                val many = reading(lines(MANY)) { limits { maximumAliasExpansion = 1 } }

                few.codes() shouldNotContain DiagnosticCodes.LIMIT_NODES
                many.codes() shouldContain DiagnosticCodes.LIMIT_NODES
            }
        }
    }

    context("the fields TraitMerge copies from a shared trait into messages") {
        mapOf("extensions" to ::extended, "tags" to ::tagged).forEach { [name, lines] ->
            test("grow with the product of messages and $name") {
                copiedFields(lines(2 * MESSAGES)) shouldBeGreaterThan GROWTH * copiedFields(lines(MESSAGES))
            }

            test("end a comparison because of its $name") {
                comparedRules(lines(2)) shouldNotContain INCOMPLETE
                comparedRules(lines(MESSAGES)) shouldContain INCOMPLETE
            }
        }
    }

    context("the places of a nested document") {
        test("share the place above them") {
            val document = loadedOf(head)
            val cursor = cursorOf(document, WorkBudget(AMPLE)).child("info", document.root)

            cursor.child("title", document.root).place.parent shouldBeSameInstanceAs cursor.place
        }

        test("cost the same steps at every depth") {
            val steps = List(DEPTHS) { depth -> readingSteps(depth + 1) }

            steps.zipWithNext { less, more -> more - less }.distinct().size shouldBe 1
        }
    }
})
