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

package com.davils.kapi.mcp.protocol.core

import com.davils.kapi.mcp.protocol.core.internal.SelectiveLoggerFactory
import com.davils.kore.core.annotation.DavilsInternal
import io.github.oshai.kotlinlogging.KotlinLoggingConfiguration

/**
 * Keeps the official SDK of the Model Context Protocol from logging.
 *
 * The SDK logs the arguments of tools, whole messages and the ids of sessions, on some platforms to the standard
 * output, which belongs to the protocol alone when a server speaks over it.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object SdkLogging {
    /**
     * Silences the loggers of the SDK, which it creates when its classes are first used, and leaves every other logger
     * of kotlin-logging as it is. Does nothing if they are silent already.
     *
     * On WebAssembly a logger carries the name of its file without the package, so there a logger of any file named
     * `Protocol.kt`, `Client.kt` or `serializers.kt` that is created afterwards is silent too.
     *
     * On macOS a logger has no name, so there the function that creates it tells whether it belongs to the SDK. In a
     * program whose symbols were stripped nothing tells it, and every logger without a name is silent.
     *
     * @since 2.3.0
     */
    public fun silence() {
        val current = KotlinLoggingConfiguration.loggerFactory
        if (current is SelectiveLoggerFactory) return
        KotlinLoggingConfiguration.logStartupMessage = false
        KotlinLoggingConfiguration.loggerFactory = SelectiveLoggerFactory(current)
    }
}
