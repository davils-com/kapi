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
import com.davils.kapi.mcp.client.internal.Asker
import com.davils.kapi.mcp.client.internal.Opened
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.flow.Flow

internal class Listener(private val settings: ConnectionSettings, private val asker: Asker) {
    suspend fun listen(opened: Opened, wishes: Flow<Wish>, heard: (asked: Wish, granted: Wish) -> Unit): Setback? {
        val offers = Offers(opened.details.capabilities)
        val stateless = StatelessListening(settings = settings, asker = asker, talk = opened.talk, offers = offers)
        val listening = stateless.takeIf { opened.details.protocolVersion == ProtocolVersions.STATELESS }
            ?: SessionListening(settings = settings, asker = asker, talk = opened.talk, offers = offers)
        return listening.listen(wishes, heard)
    }
}
