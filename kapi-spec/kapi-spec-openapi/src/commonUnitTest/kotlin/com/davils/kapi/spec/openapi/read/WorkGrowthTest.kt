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

package com.davils.kapi.spec.openapi.read

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.core.source.SourceDocument
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.DocumentBuilder
import com.davils.kapi.spec.openapi.Version
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.diagnostic.Findings
import com.davils.kapi.spec.openapi.fixture.EMPTY_PATHS
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.configuration
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.nested
import com.davils.kapi.spec.openapi.fixture.petstoreUri
import com.davils.kapi.spec.openapi.fixture.readable
import com.davils.kapi.spec.openapi.fixture.reading
import com.davils.kapi.spec.openapi.fixture.yamlOf
import com.davils.kapi.spec.openapi.model.path.OperationBuilder
import com.davils.kapi.spec.openapi.model.path.PathTemplate
import com.davils.kapi.spec.openapi.upgrade.ComponentUpgrade
import com.davils.kapi.spec.openapi.upgrade.Located
import com.davils.kapi.spec.openapi.upgrade.PathUpgrade
import com.davils.kapi.spec.openapi.upgrade.Trees
import com.davils.kapi.spec.openapi.upgrade.UpgradeContext
import com.davils.kapi.spec.openapi.upgrade.UpgradeNotes
import com.davils.kapi.spec.openapi.upgrade.nodeOfLines
import com.davils.kapi.spec.openapi.validation.PathItemRules
import com.davils.kapi.spec.openapi.validation.PathParameters
import com.davils.kapi.spec.openapi.validation.PathRules
import com.davils.kapi.spec.openapi.validation.QueryStringRules
import com.davils.kapi.spec.openapi.validation.RuleScope
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.io.bytestring.ByteString

private const val PATHS: String = "paths:"

private const val FEW: Int = 8

private const val MANY: Int = 100

private const val LETTERS: Int = 400

private const val AMPLE: Long = 1_000_000L

private const val GROWTH: Long = 3L

private val swaggerHead: List<String> = listOf("swagger: '2.0'", "info: {title: Petstore, version: 1.0.0}")

private fun each(size: Int, line: (Int) -> String): List<String> = List(size, line)

private fun sharedPathItem(size: Int): List<String> = buildList {
    addAll(head31)
    add(PATHS)
    addAll(each(size) { index -> $$"  /p$$index: {$ref: '#/components/pathItems/Shared'}" })
    add("components:")
    add("  pathItems:")
    add("    Shared:")
    add("      parameters:")
    addAll(each(size) { index -> "        - {name: h$index, in: header, schema: {}}" })
    add("      get:")
    add("        parameters:")
    addAll(each(size) { index -> "          - {name: q$index, in: query, schema: {}}" })
}

private fun sharedName(size: Int): List<String> = buildList {
    addAll(head31)
    add(PATHS)
    addAll(each(size) { index -> $$"  /p$$index: {$ref: '#/components/pathItems/Shared'}" })
    add("components:")
    add("  parameters: {Long: {name: ${"n".repeat(LETTERS * size)}, in: query, schema: {}}}")
    add($$"  pathItems: {Shared: {parameters: [{$ref: '#/components/parameters/Long'}], get: {}}}")
}

private fun undeclaredParameters(size: Int): List<String> = buildList {
    addAll(listOf("openapi: 3.2.0") + head31.drop(1))
    add(PATHS)
    add("  ${templateOf(size)}:")
    add("    additionalOperations:")
    addAll(each(size) { index -> "      M$index: {}" })
}

private fun templateOf(size: Int): String = "/" + each(size) { index -> "{a$index}" }.joinToString("/")

private fun typesOf(size: Int): String = each(size) { index -> "a/$index" }.toString()

private fun responsesOfOperations(size: Int): List<String> = buildList {
    addAll(swaggerHead)
    add("produces: ${typesOf(size)}")
    add(PATHS)
    addAll(each(size) { index -> "  /p$index: {get: {responses: {'200': {description: Done, schema: {}}}}}" })
}

private fun sharedContentType(size: Int): List<String> = buildList {
    addAll(swaggerHead)
    add("parameters: {T: {name: Content-Type, in: header, type: string, enum: ${typesOf(size)}}}")
    add(PATHS)
    addAll(each(size) { index -> $$"  /p$$index: {get: {parameters: [{$ref: '#/parameters/T'}], responses: {}}}" })
}

private fun sharedResponses(size: Int): List<String> = buildList {
    addAll(swaggerHead)
    add("produces: ${typesOf(size)}")
    add(EMPTY_PATHS)
    add("responses:")
    addAll(each(size) { index -> "  R$index: {description: Done, schema: {}}" })
}

private fun stepsOf(work: (WorkBudget) -> Unit): Long {
    val budget = WorkBudget(AMPLE)
    work(budget)
    return AMPLE - budget.remaining
}

private fun scopeOf(document: Document, budget: WorkBudget): RuleScope {
    val configuration = configuration()
    return RuleScope(
        document = document,
        limits = configuration.limits,
        findings = Findings(configuration.severities, configuration.limits.maximumDiagnostics),
        documents = emptyList(),
        budget = budget,
        baseOf = { uri -> uri },
    )
}

private suspend fun ruleSteps(lines: List<String>, rule: (RuleScope) -> Unit): Long {
    val document = reading(lines).readable()
    val budget = WorkBudget(AMPLE)
    val scope = scopeOf(document, budget)
    scope.elements.shouldNotBeEmpty()
    val available = budget.remaining
    rule(scope)
    return available - budget.remaining
}

private fun loadedOf(lines: List<String>): LoadedDocument {
    val text = yamlOf(lines)
    return LoadedDocument(text, nodeOfLines(lines), SourceDocument(petstoreUri, text.length, ByteString()))
}

private fun upgradeSteps(lines: List<String>, upgrade: (UpgradeContext, YamlNode) -> Unit): Long {
    val document = loadedOf(lines)
    val configuration = configuration()
    val findings = Findings(configuration.severities, configuration.limits.maximumDiagnostics)
    val notes = UpgradeNotes(document, findings)
    return stepsOf { budget -> upgrade(UpgradeContext(document.root, notes, budget) { _, _ -> }, document.root) }
}

private fun upgradePaths(context: UpgradeContext, root: YamlNode) {
    val paths = root["paths"].shouldNotBeNull()
    val upgrade = PathUpgrade(context)
    Trees.keyed(paths) { path, item -> upgrade.upgraded(Located(item, JsonPointer.of("paths", path))) }
}

private fun parameterSteps(size: Int): Long {
    val document = DocumentBuilder().build()
    val template = PathTemplate(templateOf(size))
    val own = template.parameters.toSet()
    return stepsOf { budget ->
        val parameters = PathParameters(scopeOf(document, budget), template, emptySet())
        repeat(size) { parameters.check(OperationBuilder().build(), own) }
    }
}

private fun readingSteps(depth: Int): Long {
    val deep = nested(open = "{type: array, items: ", leaf = "{}", close = "}", levels = depth)
    val document = loadedOf(head31 + EMPTY_PATHS + "components: {schemas: {Deep: $deep}}")
    return stepsOf { budget -> DocumentReader.fill(cursorOf(document, budget), Version.Upgraded) }
}

private fun cursorOf(document: LoadedDocument, budget: WorkBudget): Cursor {
    val configuration = configuration()
    val scope = ReadScope(
        configuration = configuration,
        family = VersionFamily.V31,
        findings = Findings(configuration.severities, configuration.limits.maximumDiagnostics),
        budget = budget,
    )
    return Cursor(scope = scope, document = document, place = Place.ROOT, node = document.root)
}

private val products: List<WorkProduct> = listOf(
    WorkProduct("PathRules: paths by the parameters of a shared path item", ::sharedPathItem) { size ->
        ruleSteps(sharedPathItem(size), PathRules::check)
    },
    WorkProduct("QueryStringRules: paths by the parameters of a shared operation", ::sharedPathItem) { size ->
        ruleSteps(sharedPathItem(size), QueryStringRules::check)
    },
    WorkProduct("PathItemRules: paths by the fields of a shared path item", ::sharedPathItem) { size ->
        ruleSteps(sharedPathItem(size), PathItemRules::check)
    },
    WorkProduct("PathRules: paths by the length of a shared name", ::sharedName) { size ->
        ruleSteps(sharedName(size), PathRules::check)
    },
    WorkProduct("QueryStringRules: paths by the length of a shared name", ::sharedName) { size ->
        ruleSteps(sharedName(size), QueryStringRules::check)
    },
    WorkProduct("PathParameters: operations by the names of a path", ::undeclaredParameters, ::parameterSteps),
    WorkProduct("ResponseUpgrade: responses by the types of the document", ::responsesOfOperations) { size ->
        upgradeSteps(responsesOfOperations(size), ::upgradePaths)
    },
    WorkProduct("OperationUpgrade: operations by the types of a shared parameter", ::sharedContentType) { size ->
        upgradeSteps(sharedContentType(size), ::upgradePaths)
    },
    WorkProduct("ComponentUpgrade: shared responses by the types of the document", ::sharedResponses) { size ->
        upgradeSteps(sharedResponses(size)) { context, root -> ComponentUpgrade(context).upgraded(root) }
    },
)

class WorkGrowthTest : FunSpec({
    context("the steps of work that multiplies two parts of a document") {
        products.forEach { product ->
            test("grow with their product in ${product.name}") {
                product.steps(2 * FEW) shouldBeGreaterThan GROWTH * product.steps(FEW)
            }

            test("end the reading in ${product.name}") {
                val few = reading(product.lines(2)) { limits { maximumAliasExpansion = 1 } }
                val many = reading(product.lines(MANY)) { limits { maximumAliasExpansion = 1 } }

                few.codes() shouldNotContain DiagnosticCodes.LIMIT_NODES
                many.codes() shouldContain DiagnosticCodes.LIMIT_NODES
            }
        }
    }

    context("the places of a nested document") {
        test("share the place above them") {
            val document = loadedOf(head31)
            val cursor = cursorOf(document, WorkBudget(AMPLE)).child("info", document.root)

            cursor.child("title", document.root).place.parent shouldBeSameInstanceAs cursor.place
        }

        test("cost the same steps at every depth") {
            val steps = List(FEW) { depth -> readingSteps(depth + 1) }

            steps.zipWithNext { less, more -> more - less }.distinct().size shouldBe 1
        }
    }
})
