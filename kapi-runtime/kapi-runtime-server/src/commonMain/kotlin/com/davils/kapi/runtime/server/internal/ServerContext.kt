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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.conditional.HttpDate
import com.davils.kapi.runtime.server.ServerLimits
import kotlinx.serialization.json.Json
import kotlin.time.Clock

internal class ServerContext(
    val codecs: Codecs,
    val limits: ServerLimits,
    val problems: ProblemReplies,
    val clock: Clock,
    val log: ServerLog,
) {
    val lenientJson: Json = Json(codecs.json) { isLenient = true }

    fun now(): HttpDate = HttpDate(clock.now().epochSeconds)
}
