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
import com.davils.kapi.mcp.client.internal.Endurance
import com.davils.kapi.mcp.client.listening.ListeningSettings
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.kapi.mcp.core.Contribution
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration

internal class Mirror(
    private val hub: Hub,
    private val settings: ListeningSettings,
    private val offered: suspend () -> Outcome<Contribution, RemoteFailure>,
) {
    fun contributions(): Flow<Outcome<Contribution, RemoteFailure>> = flow {
        var isOffered = false
        hub.changes(DefinitionKind.entries.toSet(), emptySet()).collect { changes ->
            val found = when (val last = changes.last()) {
                is ServerChange.Interrupted -> Outcome.Failure(last.failure)

                is ServerChange.Ended -> Outcome.Failure(last.failure).takeIf { isOffered } ?: settled()

                ServerChange.Listening,
                is ServerChange.Definitions,
                is ServerChange.Contents,
                -> settled()
            }
            isOffered = isOffered || found is Outcome.Success
            emit(found)
        }
    }

    private suspend fun FlowCollector<Outcome<Contribution, RemoteFailure>>.settled():
        Outcome<Contribution, RemoteFailure> {
        val pauses = Pauses(settings)
        var found = offered()
        while (found is Outcome.Failure && Endurance.isTemporary(found.failure)) {
            emit(found)
            delay(pauses.after(Duration.ZERO))
            found = offered()
        }
        return found
    }
}
