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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.kapi.mcp.core.ContributionLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration

private const val NOTE: String = "note://a"

private const val OTHER: String = "note://b"

private const val FLOOD: Int = 700

private val tools: ServerChange = ServerChange.Definitions(DefinitionKind.Tool)

class EarTest : FunSpec({
    test("who collects slowly is told once about several of the same, in the order of the last ones") {
        val ear = Ear(setOf(DefinitionKind.Tool), setOf(NOTE))
        ear.begin(generation = 1)
        ear.begin(generation = 1)
        listOf(tools, ServerChange.Contents(NOTE), tools).forEach(ear::tell)
        ear.changes(Duration.ZERO) shouldBe listOf(ServerChange.Listening, ServerChange.Contents(NOTE), tools)
        ear.begin(generation = 2)
        ear.changes(Duration.ZERO) shouldBe listOf(ServerChange.Listening)
    }

    test("what changed before the server is heard is part of what is outdated then") {
        val ear = Ear(setOf(DefinitionKind.Tool), setOf(NOTE))
        ear.tell(tools)
        ear.changes(Duration.ZERO) shouldBe emptyList()
        listOf(RemoteFailure.TimedOut, RemoteFailure.Closed).forEach { failure ->
            ear.tell(ServerChange.Interrupted(failure))
        }
        ear.tell(tools)
        ear.begin(generation = 1)
        ear.tell(ServerChange.Listening)
        val interrupted = ServerChange.Interrupted(RemoteFailure.Closed)
        ear.changes(Duration.ZERO) shouldBe listOf(interrupted, ServerChange.Listening)
        ear.tell(tools)
        ear.begin(generation = 2)
        ear.tell(ServerChange.Ended(RemoteFailure.Closed))
        ear.changes(Duration.ZERO) shouldBe listOf(ServerChange.Listening, ServerChange.Ended(RemoteFailure.Closed))
    }

    test("an ear hears what it wants to hear") {
        val ear = Ear(setOf(DefinitionKind.Template), setOf(NOTE))
        val template = ServerChange.Definitions(DefinitionKind.Template)
        ear.begin(generation = 1)
        val told = listOf(tools, ServerChange.Contents("${NOTE}b"), template)
        told.forEach(ear::tell)
        ear.changes(Duration.ZERO) shouldBe listOf(ServerChange.Listening, template)
    }

    test("a server that names ever more resources fills no memory, and none of its changes is lost") {
        val ear = Ear(setOf(DefinitionKind.Tool), setOf(NOTE, OTHER))
        ear.begin(generation = 1)
        ear.tell(ServerChange.Contents(OTHER))
        repeat(FLOOD) { number -> ear.tell(ServerChange.Contents("$NOTE/$number")) }
        val changes = ear.changes(Duration.ZERO)
        (changes.size < FLOOD) shouldBe true
        val [first, second, third] = changes
        listOf(first, second, third) shouldBe
            listOf(ServerChange.Listening, ServerChange.Contents(OTHER), ServerChange.Contents(NOTE))
        changes.last() shouldBe ServerChange.Contents("$NOTE/${FLOOD - 1}")
        ear.tell(ServerChange.Contents(NOTE + "/a".repeat(ContributionLimits.MAX_URI_LENGTH)))
        ear.changes(Duration.ZERO) shouldBe listOf(ServerChange.Contents(NOTE))
    }

    test("a wish is in another one with every list and every resource") {
        val all = Wish.of(DefinitionKind.entries.toSet(), setOf(NOTE))
        val table = listOf(
            Wish.NONE to true,
            Wish.of(setOf(DefinitionKind.Tool), setOf(NOTE)) to true,
            Wish.of(emptySet(), setOf(OTHER)) to false,
            Wish(lists = setOf("notifications/other"), resources = emptySet()) to false,
        )
        table.forEach { [wish, isIn] -> (wish in all) shouldBe isIn }
        Wish.NONE.isEmpty shouldBe true
        all.isEmpty shouldBe false
    }
})
