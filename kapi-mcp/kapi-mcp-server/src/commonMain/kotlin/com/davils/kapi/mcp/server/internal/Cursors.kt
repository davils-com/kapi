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

import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import kotlin.io.encoding.Base64

internal object Cursors {
    private val encoding: Base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

    fun after(name: String): String = encoding.encode(name.encodeToByteArray())

    fun nameOf(cursor: String?): Outcome<String?, ProtocolFailure> {
        if (cursor == null) return Outcome.Success(null)
        val name = isolated { encoding.decode(cursor).decodeToString(throwOnInvalidSequence = true) }.getOrNull()
        return name?.let { found -> Outcome.Success(found) }
            ?: Outcome.Failure(ProtocolFailure.invalidParams("cursor is none of this server"))
    }
}
