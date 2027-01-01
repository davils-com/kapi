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

package com.davils.kapi.mcp.server.line

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.internal.Introductions
import com.davils.kapi.mcp.server.internal.LineReader
import com.davils.kapi.mcp.server.internal.LineTalk
import com.davils.kapi.mcp.server.internal.LineWriter
import com.davils.kapi.mcp.server.internal.Methods
import com.davils.kapi.mcp.server.internal.Versions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.io.Sink
import kotlinx.io.Source

/**
 * Offers a catalog to the program that started this one, one message per line over its standard input and output.
 * Made with [lineServer].
 *
 * It speaks the version 2026-07-28 and the versions before it. Nothing else may be written to the output meanwhile, so
 * a program that logs does so to standard error. Whoever starts the program may use everything in the catalog the
 * settings allow; nothing is authenticated. Thread-safe, and one server serves any number of pairs.
 *
 * @property settings the settings of the server.
 * @since 2.3.0
 */
public class LineServer internal constructor(
    private val catalog: Catalog,
    private val profile: ServerProfile,
    public val settings: LineServerSettings,
) {
    private val introductions: Introductions = Introductions(catalog, profile, Versions(hasHandshakes = true))

    /**
     * Serves one client until it closes its side.
     *
     * A thread that reads a console cannot be interrupted. A caller that gives up earlier closes [input] besides
     * cancelling the coroutine.
     *
     * @param input where the client writes, such as the standard input. The caller closes it.
     * @param output where the client reads, such as the standard output. The caller closes it.
     * @since 2.3.0
     */
    public suspend fun serve(input: Source, output: Sink) {
        val scope = CoroutineScope(settings.context + SupervisorJob(currentCoroutineContext()[Job]))
        val talk = LineTalk(
            methods = Methods(catalog, profile, scope),
            introductions = introductions,
            settings = settings,
            writer = LineWriter(output, settings.blocking),
        )
        try {
            talk.run(LineReader(input, settings.maxLineBytes))
        } finally {
            scope.cancel()
        }
    }

    /**
     * Shows the settings.
     *
     * @return the server as text.
     * @since 2.3.0
     */
    override fun toString(): String = "LineServer($settings)"
}
