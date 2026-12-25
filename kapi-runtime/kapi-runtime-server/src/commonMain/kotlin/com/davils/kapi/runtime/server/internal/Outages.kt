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

import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.reply.Reply

internal class Outages(private val server: ApiServer, private val name: String) {
    private val waits = RetryWaits(server.settings.entropy)

    fun reported(failure: Throwable) {
        server.telemetry.failed(name, failure)
        server.context.log.uncheckable(name, failure)
    }

    fun reply(): Reply = server.context.problems.unavailable(waits.next())
}
