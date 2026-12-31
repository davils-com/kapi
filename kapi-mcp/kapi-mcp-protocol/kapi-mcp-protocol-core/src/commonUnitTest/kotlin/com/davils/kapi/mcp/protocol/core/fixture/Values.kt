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

package com.davils.kapi.mcp.protocol.core.fixture

import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal const val INVALID_PARAMS: Int = -32_602

internal fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal fun <T> Outcome<T, *>.value(): T = shouldBeInstanceOf<Outcome.Success<T>>().value

internal fun Outcome<*, ProtocolFailure>.problem(): String {
    val failure = shouldBeInstanceOf<Outcome.Failure<ProtocolFailure>>().failure
    check(failure.code == INVALID_PARAMS) { "The code is ${failure.code}" }
    return failure.message
}
