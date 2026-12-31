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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.internal.Asker
import com.davils.kapi.mcp.client.internal.Endurance
import com.davils.kapi.mcp.client.internal.Question
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.client.internal.Talk
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class SessionListening(
    private val settings: ConnectionSettings,
    private val asker: Asker,
    private val talk: Talk,
    private val offers: Offers,
) : Listening {
    override suspend fun listen(wishes: Flow<Wish>, heard: (asked: Wish, granted: Wish) -> Unit): Setback? =
        coroutineScope {
            val end = CompletableDeferred<Setback?>()
            val opening = CompletableDeferred<Unit>()
            val _ = launch { end.complete(open { opening.complete(Unit) }) }
            val _ = launch {
                opening.await()
                subscribed(wishes = wishes, heard = heard, end = end)
            }
            val setback = end.await()
            coroutineContext.cancelChildren()
            setback
        }

    private suspend fun open(opened: () -> Unit): Setback? {
        val outcome = withTimeoutOrNull(settings.listening.maxAge) {
            asker.over<Unit>(talk) { Outcome.Failure(talk.hear(opened)) }
        }
        val setback = outcome?.failureOrNull() ?: return null
        return setback.takeUnless { found -> found.failure == noStream } ?: Setback(RemoteFailure.Unsupported)
    }

    private suspend fun subscribed(
        wishes: Flow<Wish>,
        heard: (asked: Wish, granted: Wish) -> Unit,
        end: CompletableDeferred<Setback?>,
    ) {
        val held = mutableSetOf<String>()
        try {
            wishes.collect { wish ->
                val offered = offers.within(wish)
                (held - offered.resources).forEach { uri ->
                    held -= uri
                    val _ = ask(MethodNames.UNSUBSCRIBE, uri)
                }
                val missed = (offered.resources - held).firstNotNullOfOrNull { uri -> subscribe(uri, held) }
                if (missed != null) {
                    end.complete(missed)
                    awaitCancellation()
                }
                heard(wish, Wish(lists = offered.lists, resources = held.toSet()))
            }
        } finally {
            withContext(NonCancellable) { leave(held) }
        }
    }

    private suspend fun subscribe(uri: String, held: MutableSet<String>): Setback? {
        val setback = ask(MethodNames.SUBSCRIBE, uri)
        if (setback == null) held += uri
        return setback?.takeIf(Endurance::isTemporary)
    }

    private suspend fun leave(held: Set<String>) {
        val _ = withTimeoutOrNull(settings.closeTimeout) {
            held.forEach { uri -> val _ = ask(MethodNames.UNSUBSCRIBE, uri) }
        }
    }

    private suspend fun ask(method: String, uri: String): Setback? {
        val params = JsonObject(mapOf("uri" to JsonPrimitive(uri)))
        val question = Question(method = method, params = params, timeout = settings.timeout)
        return asker.over(talk) { talk.ask(question) }.failureOrNull()
    }

    private companion object {
        private const val METHOD_NOT_ALLOWED: Int = 405

        private val noStream: RemoteFailure = RemoteFailure.Rejected(METHOD_NOT_ALLOWED)
    }
}
