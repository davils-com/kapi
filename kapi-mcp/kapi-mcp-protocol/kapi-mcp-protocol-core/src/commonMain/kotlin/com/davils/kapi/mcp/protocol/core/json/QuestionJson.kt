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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement

/**
 * Writes the questions of a server and reads their answers, whatever they ask for.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object QuestionJson {
    /**
     * Writes a question.
     *
     * @param request the question.
     * @return the method and the parameters of the question.
     * @since 2.3.0
     */
    public fun write(request: InputRequest): InputQuestion = when (request) {
        is InputRequest.Personal -> InputQuestion(MethodNames.ELICIT, InputJson.write(request))
        is InputRequest.Sampling -> InputQuestion(MethodNames.SAMPLE, SamplingJson.write(request))
        is InputRequest.Roots -> InputQuestion(MethodNames.LIST_ROOTS, Reading.EMPTY)
    }

    /**
     * Reads the answer to a question.
     *
     * @param value the answer, which may come from an attacker.
     * @param kind what the question asked for.
     * @return the answer, or `null` if [value] is none to such a question.
     * @since 2.3.0
     */
    public fun answerOrNull(value: JsonElement, kind: InputKind): InputAnswer? = when (kind) {
        InputKind.Form, InputKind.Link -> InputJson.answerOrNull(value)
        InputKind.Sampling -> SamplingJson.answerOrNull(value)
        InputKind.Roots -> RootsJson.answerOrNull(value)
    }
}
