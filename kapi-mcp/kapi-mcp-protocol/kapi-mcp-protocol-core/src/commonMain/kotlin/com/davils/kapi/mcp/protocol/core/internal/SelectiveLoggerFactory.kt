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

import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KLoggerFactory

internal const val SDK: String = "io.modelcontextprotocol."

internal class SelectiveLoggerFactory(private val others: KLoggerFactory) : KLoggerFactory {
    override fun logger(name: String): KLogger = SilentLogger(name).takeIf { isOfSdk(name) } ?: others.logger(name)

    private fun isOfSdk(name: String): Boolean =
        name.startsWith(SDK) || name in packagelessLoggers || (name.isEmpty() && isNamelessOfSdk())
}
