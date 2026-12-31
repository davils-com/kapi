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

package com.davils.kapi.mcp.protocol.core.internal

import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull

@OptIn(DavilsInternal::class)
internal object FailureJson {
    fun write(failure: ProtocolFailure): JsonObject = buildJsonObject {
        put(Rpc.CODE, JsonPrimitive(failure.code))
        put(Members.MESSAGE, JsonPrimitive(failure.message))
        failure.data?.let { data -> put(Rpc.DATA, data) }
    }

    fun read(value: JsonElement): ProtocolFailure {
        val members = value as? JsonObject
        val code = members?.let(::codeIn)
        val message = members?.get(Members.MESSAGE)?.textOrNull()
        if (code == null || message == null) return ProtocolFailure.INTERNAL
        return ProtocolFailure(code, message, members[Rpc.DATA])
    }

    fun codeIn(members: JsonObject): Int? =
        (members[Rpc.CODE] as? JsonPrimitive)?.takeIf { code -> !code.isString }?.intOrNull
}
