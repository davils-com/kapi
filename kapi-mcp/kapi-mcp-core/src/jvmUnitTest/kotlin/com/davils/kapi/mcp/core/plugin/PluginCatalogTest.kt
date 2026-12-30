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

package com.davils.kapi.mcp.core.plugin

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainOnly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val FIRST: String = "first"

private const val SECOND: String = "second"

private const val CALLERS: Int = 8

private const val CALLS: Int = 2_000

private val given = arguments("text" to "hello")

private val answered: CallOutcome<ToolReply> = CallOutcome.Answered(ToolResult.structured(given))

private val left: List<CallOutcome<ToolReply>> =
    listOf(CallOutcome.Unavailable(Unavailability.Draining), CallOutcome.Unknown)

class PluginCatalogTest : FunSpec({
    test("a plugin leaves under load without cutting a call off, and its classes with it") {
        val catalog = catalogOf { limits { maxConcurrentCalls = CALLS } }
        val first = add(catalog, FIRST)
        catalog.add(PluginLoader().contributionOf(SECOND)) shouldBe Outcome.Success(Unit)

        val [leaving, staying] = underLoad(catalog)

        staying shouldContainOnly listOf(answered)
        leaving.filterNot { outcome -> outcome == answered || outcome in left }.shouldBeEmpty()
        leaving shouldContain CallOutcome.Unknown
        isCollected(first) shouldBe true
        catalog.call("${SECOND}_echo", given) shouldBe answered
    }
})

private fun add(catalog: Catalog, namespace: String): WeakReference<PluginLoader> {
    val loader = PluginLoader()
    catalog.add(loader.contributionOf(namespace)) shouldBe Outcome.Success(Unit)
    return WeakReference(loader)
}

private suspend fun underLoad(
    catalog: Catalog,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): Pair<List<CallOutcome<ToolReply>>, List<CallOutcome<ToolReply>>> = withContext(dispatcher) {
    val leaving = List(CALLERS) { calling(catalog, FIRST) }
    val staying = calling(catalog, SECOND)
    delay(1.milliseconds)
    catalog.drain(setOf(FIRST))
    catalog.remove(setOf(FIRST))
    leaving.awaitAll().flatten() to staying.await()
}

private fun CoroutineScope.calling(catalog: Catalog, namespace: String): Deferred<List<CallOutcome<ToolReply>>> =
    async { List(CALLS) { catalog.call("${namespace}_echo", given) } }

private suspend fun isCollected(loader: WeakReference<PluginLoader>): Boolean {
    val isGone = withTimeoutOrNull(10.seconds) {
        while (loader.get() != null) {
            System.gc()
            delay(20.milliseconds)
        }
        true
    }
    return isGone == true
}
