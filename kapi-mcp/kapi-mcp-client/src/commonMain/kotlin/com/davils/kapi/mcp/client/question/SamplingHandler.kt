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

package com.davils.kapi.mcp.client.question

import com.davils.kapi.mcp.core.reply.InputAnswer

/**
 * Lets a server use the model of the application.
 *
 * @since 2.3.0
 */
public fun interface SamplingHandler {
    /**
     * Asks the model, after a person agreed to it. The call of the server waits for it, at most as long as
     * [AnswerSettings.timeout].
     *
     * @param request what the server wants.
     * @return what the model said and a person let through, or `null` if the server gets nothing. A failure counts as
     * nothing.
     * @since 2.3.0
     */
    public suspend fun sample(request: SamplingRequest): InputAnswer.Sampled?
}
