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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.fixture.DELETE
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.invalid
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.fixture.reading
import com.davils.kapi.mcp.core.fixture.reply
import com.davils.kapi.mcp.core.fixture.requiringSchemas
import com.davils.kapi.mcp.core.fixture.text
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.principal.currentPrincipal
import com.davils.kore.core.principal.principal
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.time.Duration

private const val DONE: String = "done"
private const val PATH: String = "path"
private const val TICKETS: String = "tickets"
private const val TICKETS_READ: String = "tickets_read"

private val ada: Caller = Caller(principal("ada"))

class CatalogTest : FunSpec({
    test("offers what contributions hold, sorted and with the namespace before the name") {
        val catalog = catalogOf(tickets(), files())

        catalog.snapshot.tools.map { offer -> offer.name } shouldContainExactly
            listOf(DELETE, READ, TICKETS_READ)
        catalog.snapshot.servers.map { offer -> offer.name } shouldContainExactly listOf("tickets/tracker")
        catalog.snapshot.instructions shouldBe mapOf(TICKETS to "Ask first.")
        catalog.snapshot shouldBe catalogOf(files(), tickets()).snapshot
        catalog.snapshot.hashCode() shouldBe catalogOf(files(), tickets()).snapshot.hashCode()
        catalog.toString() shouldBe
            "Catalog(CatalogSnapshot(tools=3, resources=0, templates=0, prompts=0, servers=1))"
        "${catalog.snapshot.tools.first()}" shouldBe "Offer(files_delete, files)"
    }

    test("calls a tool with its arguments") {
        val contribution = contribution(FILES) {
            reading(block = { input = objectSchema(PATH) }) { call -> ToolResult.structured(call.arguments) }
        }
        val catalog = catalogOf(contribution)
        val given = arguments(PATH to "a.txt")

        catalog.call(READ, given).reply() shouldBe ToolResult.structured(given)
        catalog.call(READ, arguments()) shouldBe invalid("/$PATH" to "is required")
        catalog.call("files_write", given) shouldBe CallOutcome.Unknown
    }

    test("names tools as configured") {
        val plain = catalogOf(files()) { naming = CatalogNaming.PLAIN }
        val dotted = catalogOf(files()) { naming = CatalogNaming.prefixed(".") }

        plain.call("read", arguments()).text() shouldBe DONE
        dotted.call("files.read", arguments()).text() shouldBe DONE
        listOf("", "a", " ", ".....").forEach { separator ->
            shouldThrow<IllegalArgumentException> { CatalogNaming.prefixed(separator) }
        }
    }

    test("refuses what would collide and stays unchanged") {
        val catalog = catalogOf(files()) { naming = CatalogNaming.PLAIN }
        val before = catalog.snapshot

        catalog.add(files()) shouldBe Outcome.Failure(CatalogRefusal.NamespaceTaken(FILES))
        catalog.add(tickets()) shouldBe Outcome.Failure(CatalogRefusal.NameTaken(listOf("read")))
        catalog.snapshot shouldBe before
    }

    test("refuses what exceeds the limits") {
        val catalog = catalogOf {
            limits {
                maxContributions = 1
                maxTools = 1
                maxNameLength = READ.length
            }
        }
        val single = contribution(FILES) { reading { ToolResult.text(DONE) } }

        catalog.add(files()) shouldBe Outcome.Failure(CatalogRefusal.Full("maxTools"))
        catalog.add(tickets()) shouldBe
            Outcome.Failure(CatalogRefusal.NameTooLong(listOf(TICKETS_READ), READ.length))
        catalog.add(single) shouldBe Outcome.Success(Unit)
        catalog.add(contribution("empty") { }) shouldBe Outcome.Failure(CatalogRefusal.Full("maxContributions"))
    }

    test("refuses a schema it cannot check") {
        val refusing = catalog(schemas = { Outcome.Failure("no reason") })
        val failing = catalog(schemas = { error("broken") })

        refusing.add(files()) shouldBe
            Outcome.Failure(CatalogRefusal.SchemaRefused(tool = "read", reason = "no reason"))
        failing.add(files()) shouldBe
            Outcome.Failure(CatalogRefusal.SchemaRefused(tool = "read", reason = "the schema compiler failed"))
        refusing.snapshot.tools.shouldBeEmpty()
    }

    test("refuses limits that make no sense") {
        shouldThrow<ValidationException> { catalog(requiringSchemas) { limits { maxTools = 0 } } }
        shouldThrow<ValidationException> { catalog(requiringSchemas) { limits { callTimeout = Duration.INFINITE } } }
    }

    test("replaces a contribution in one step") {
        val catalog = catalogOf(files())

        catalog.replace(files { ToolResult.text("new") }) shouldBe Outcome.Success(Unit)
        catalog.replace(tickets()) shouldBe Outcome.Success(Unit)

        catalog.call(READ, arguments()).text() shouldBe "new"
        catalog.snapshot.tools.map { offer -> offer.name } shouldContainExactly
            listOf(DELETE, READ, TICKETS_READ)
    }

    test("shows a caller only what it may see") {
        val catalog = catalogOf(files(), tickets()) {
            visibility = Visibility { offer, caller ->
                check(caller != Caller.ANONYMOUS)
                offer.namespace == FILES
            }
        }

        val tools = catalog.snapshotFor(ada).tools
        tools.mapTo(mutableSetOf()) { offer -> offer.namespace } shouldBe setOf(FILES)
        catalog.snapshotFor(ada).servers.shouldBeEmpty()
        catalog.snapshotFor(Caller.ANONYMOUS).tools.shouldBeEmpty()
        val context = callContext { caller = ada }
        catalog.call(TICKETS_READ, arguments(), context) shouldBe CallOutcome.Unknown
        catalog.call(READ, arguments(), context).text() shouldBe DONE
        catalog.call(READ, arguments()) shouldBe CallOutcome.Unknown
    }

    test("runs a handler as the principal of the caller") {
        val catalog = catalogOf(files { ToolResult.text(currentPrincipal()?.id.orEmpty()) })

        catalog.call(READ, arguments(), callContext { caller = ada }).text() shouldBe "ada"
        catalog.call(READ, arguments()).text() shouldBe ""
    }

    test("tells about every change") {
        runTest {
            val catalog = catalogOf(files())
            val sizes = mutableListOf<Int>()
            val watching = launch {
                val changes = catalog.snapshots.map { snapshot -> snapshot.tools.size }
                val open = changes.transformWhile { size ->
                    emit(size)
                    size > 0
                }
                open.toList(sizes)
            }
            yield()
            catalog.add(tickets())
            yield()
            catalog.close()
            watching.join()

            sizes shouldContainExactly listOf(files().tools.size, files().tools.size + tickets().tools.size, 0)
            catalog.snapshots.first() shouldBe catalog.snapshot
        }
    }

    test("a closed catalog takes nothing") {
        val catalog = catalogOf(files())
        repeat(2) { catalog.close() }

        catalog.add(tickets()) shouldBe Outcome.Failure(CatalogRefusal.Closed)
        catalog.replace(tickets()) shouldBe Outcome.Failure(CatalogRefusal.Closed)
        catalog.call(READ, arguments()) shouldBe CallOutcome.Unknown
        catalog.remove(setOf(FILES))
        catalog.add(files()) shouldBe Outcome.Failure(CatalogRefusal.Closed)
    }
})

private fun tickets(): Contribution = contribution(TICKETS) {
    instructions = "Ask first."
    reading { ToolResult.text(DONE) }
    server("tracker") { endpoint = RemoteEndpoint.Process("/usr/bin/tracker") }
}
