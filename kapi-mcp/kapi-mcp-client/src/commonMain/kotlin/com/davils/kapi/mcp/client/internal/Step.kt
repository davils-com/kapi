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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject

internal class Step(
    val question: Question,
    val origin: Origin,
    val number: Int = 1,
    val send: suspend (Question) -> Outcome<JsonObject, RemoteFailure>,
) {
    fun next(params: JsonObject): Step =
        Step(question = question.copy(params = params), origin = origin, number = number + 1, send = send)
}
