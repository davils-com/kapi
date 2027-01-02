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

import kotlin.experimental.ExperimentalNativeApi

private const val FUNCTION: String = "kfun:"

private val between: List<String> = listOf("kotlin.", "io.github.oshai.", "com.davils.kapi.mcp.protocol.core.internal")

@OptIn(ExperimentalNativeApi::class)
internal actual fun isNamelessOfSdk(): Boolean {
    val trace = Throwable("Where a logger is created").getStackTrace()
    val frames = trace.filter { frame -> FUNCTION in frame }
    val callers = frames.map { frame -> frame.substringAfter(FUNCTION) }
    val caller = callers.firstOrNull { name -> between.none { prefix -> name.startsWith(prefix) } }
    return caller?.startsWith(SDK) ?: true
}
