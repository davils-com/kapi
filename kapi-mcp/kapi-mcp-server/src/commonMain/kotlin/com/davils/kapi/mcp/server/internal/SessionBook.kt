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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.server.endpoint.SessionLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.identity.UuidV4
import com.davils.kore.core.principal.Principal
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class SessionBook(private val limits: SessionLimits, private val create: (String, Principal?) -> Session) {
    private val lock = Mutex()

    private val sessions = LinkedHashMap<String, Session>()

    suspend fun open(principal: Principal?): Session? {
        val expired = lock.withLock { expired() }
        expired.forEach { session -> session.close() }
        return lock.withLock {
            val own = sessions.values.count { session -> session.isOwnedBy(principal) }
            val isOwnFull = principal != null && own >= limits.maxSessionsPerPrincipal
            if (isOwnFull || sessions.size >= limits.maxSessions) return null
            val session = create(UuidV4.random().toString(), principal)
            sessions[session.id] = session
            session
        }
    }

    suspend fun find(id: String, principal: Principal?): Session? {
        val session = lock.withLock { sessions[id] }?.takeIf { found -> found.isOwnedBy(principal) } ?: return null
        val isExpired = session.isExpired()
        session.touch()
        if (isExpired) end(session)
        return session.takeUnless { isExpired }
    }

    suspend fun end(session: Session) {
        lock.withLock { sessions.remove(session.id) }
        session.close()
    }

    suspend fun close() {
        val all = lock.withLock {
            val open = sessions.values.toList()
            sessions.clear()
            open
        }
        all.forEach { session -> session.close() }
    }

    private suspend fun expired(): List<Session> {
        val found = sessions.values.filter { session -> session.isExpired() }
        found.forEach { session -> sessions.remove(session.id) }
        return found
    }
}
