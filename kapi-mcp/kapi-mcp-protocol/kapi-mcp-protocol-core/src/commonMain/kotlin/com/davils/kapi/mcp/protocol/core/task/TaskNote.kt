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

package com.davils.kapi.mcp.protocol.core.task

import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * What a server says about a task. Immutable.
 *
 * @property id what the client names it by.
 * @property status how far it is.
 * @property createdAt when it began.
 * @property updatedAt when something changed last.
 * @property timeToLive how long the server keeps it from its beginning, or `null` for as long as it runs.
 * @property pollInterval how long the client waits between two questions, or `null` if the server does not say.
 * @property detail what belongs to its status: the questions, the result or the error, by the names of the protocol.
 * @since 2.3.0
 */
@DavilsInternal
public class TaskNote(
    public val id: String,
    public val status: TaskStatus,
    public val createdAt: Instant,
    public val updatedAt: Instant,
    public val timeToLive: Duration? = null,
    public val pollInterval: Duration? = null,
    public val detail: JsonObject = JsonObject(emptyMap()),
) {
    override fun toString(): String = "TaskNote(${status.text})"
}
