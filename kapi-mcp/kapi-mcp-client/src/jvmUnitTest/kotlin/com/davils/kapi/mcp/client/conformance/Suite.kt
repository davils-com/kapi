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

package com.davils.kapi.mcp.client.conformance

import kotlinx.coroutines.future.await
import java.io.File

internal class Suite(private val script: String) {
    suspend fun failuresOf(vararg arguments: String): String {
        val command = listOf("node", script) + arguments
        val builder = ProcessBuilder(command).redirectErrorStream(true)
        builder.environment()["CLASSPATH"] = System.getProperty("java.class.path")
        val report = File.createTempFile("conformance", ".log")
        val process = builder.redirectOutput(report).start()
        try {
            val ended = process.onExit().await()
            val text = report.readText()
            return text.takeUnless { ended.exitValue() == 0 }.orEmpty()
        } finally {
            process.destroyForcibly()
            report.delete()
        }
    }

    companion object {
        val installed: Suite? = System.getenv("KAPI_MCP_CONFORMANCE")?.let(::Suite)
    }
}
