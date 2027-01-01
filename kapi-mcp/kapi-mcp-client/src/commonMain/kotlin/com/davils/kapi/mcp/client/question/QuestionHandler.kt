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
 * Asks a person what a server wants to know.
 *
 * @since 2.3.0
 */
public fun interface QuestionHandler {
    /**
     * Asks. The call of the server waits for it, at most as long as [AnswerSettings.timeout].
     *
     * @param question the question.
     * @return what the person said, [InputAnswer.Accepted] without content for a link the person visits. A failure and
     * the end of the time count as [InputAnswer.Cancelled].
     * @since 2.3.0
     */
    public suspend fun answer(question: ServerQuestion): InputAnswer.Personal
}
