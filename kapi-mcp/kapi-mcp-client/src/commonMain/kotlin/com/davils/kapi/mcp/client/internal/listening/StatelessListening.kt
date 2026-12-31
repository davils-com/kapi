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
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.client.internal.Talk
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class StatelessListening(
    private val settings: ConnectionSettings,
    private val asker: Asker,
    private val talk: Talk,
    private val offers: Offers,
) : Listening {
    override suspend fun listen(wishes: Flow<Wish>, heard: (asked: Wish, granted: Wish) -> Unit): Setback? =
        coroutineScope {
            val end = CompletableDeferred<Setback?>()
            val _ = launch { rounds(scope = this, wishes = wishes, heard = heard, end = end) }
            val setback = end.await()
            coroutineContext.cancelChildren()
            setback
        }

    private suspend fun rounds(
        scope: CoroutineScope,
        wishes: Flow<Wish>,
        heard: (asked: Wish, granted: Wish) -> Unit,
        end: CompletableDeferred<Setback?>,
    ) {
        var held: Job? = null
        wishes.collect { wish ->
            val earlier = held
            val opening = CompletableDeferred<Unit>()
            held = scope.launch {
                val setback = asked(wish) { granted ->
                    heard(wish, granted)
                    opening.complete(Unit)
                }
                val isCrowded = earlier != null && !opening.isCompleted
                end.complete(setback?.copy(isPassing = setback.isPassing || isCrowded))
            }
            withTimeoutOrNull(settings.timeout) { opening.await() } ?: end.complete(LATE)
            earlier?.cancelAndJoin()
            delay(settings.listening.settle)
        }
    }

    private suspend fun asked(wish: Wish, heard: (Wish) -> Unit): Setback? {
        val offered = offers.within(wish)
        if (offered.isEmpty) {
            heard(Wish.NONE)
            awaitCancellation()
        }
        val outcome = asker.over(talk) {
            talk.listen(offered.toFilter(), settings.listening.maxAge) { filter -> heard(Wish.of(filter)) }
        }
        return when (outcome) {
            is Outcome.Success -> ENDED
            is Outcome.Failure -> outcome.failure.takeUnless { setback -> setback.failure == RemoteFailure.TimedOut }
        }
    }

    private companion object {
        private val LATE: Setback = Setback(RemoteFailure.TimedOut)

        private val ENDED: Setback =
            Setback(RemoteFailure.Unreachable("The server ended the subscription"), isPassing = true)
    }
}
