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

package com.davils.kapi.mcp.core.internal

import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

internal fun Flow<Unit>.boundedBy(gate: CallGate): Flow<Unit> {
    val updates = this
    val bounded = channelFlow {
        val collecting = launch { val _ = attempted { updates.collect { send(Unit) } } }
        select {
            gate.onWithdrawn { }
            collecting.onJoin { }
        }
        collecting.cancel()
    }
    return bounded.conflate()
}
