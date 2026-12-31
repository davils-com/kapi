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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

internal object Links {
    fun wantedIn(failure: RemoteFailure): Map<String, InputQuestion> {
        val refusal = failure as? RemoteFailure.Refused
        val data = refusal?.data.takeIf { refusal?.code == ErrorCodes.LINK_REQUIRED } as? JsonObject
        val asked = (data?.get("elicitations") as? JsonArray).orEmpty()
        val links = asked.filterIsInstance<JsonObject>().take(ContributionLimits.MAX_QUESTIONS)
        return links.withIndex().associate { [index, params] -> "$index" to InputQuestion(MethodNames.ELICIT, params) }
    }

    fun areVisited(answers: Map<String, JsonObject>): Boolean =
        answers.values.all { answer -> Replies.textIn(answer, "action") == "accept" }
}
