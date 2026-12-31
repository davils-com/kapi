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

package com.davils.kapi.mcp.client.process

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.ConnectionSettingsBuilder
import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.client.connection
import com.davils.kapi.mcp.client.process.internal.ProgramLine
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.knot.process.ProcessLauncher
import com.davils.kore.core.validation.report.ValidationException
import kotlinx.coroutines.CoroutineScope

/**
 * Prepares a connection to a server that is a program on this machine. Its first question starts the program, and
 * [Connection.close] ends it.
 *
 * ```
 * val launcher = processLauncher(scope, Dispatchers.IO) { name = "mcp" }
 * val server = remoteServer("files") {
 *     endpoint = RemoteEndpoint.Process("/usr/bin/files-server", arguments = listOf("--root", "/srv"))
 * }
 * val watched: ProcessLineSettingsBuilder.() -> Unit = {
 *     environment = environment(Environment.SYSTEM) { filter { include("HOME") } }
 * }
 * val files = connection(launcher, scope, server, line = watched) { clientName = "my-app" }
 * ```
 *
 * A program runs with the rights of the application and may do whatever the application may do, whatever its tools say.
 * So whoever takes the description of a server from somewhere else, such as from a plugin or a file, shows the program
 * and its arguments to a person and asks before this connection is used.
 *
 * @param launcher starts the program.
 * @param scope the scope the output of the program is read in; cancelling it ends the program.
 * @param server the server.
 * @param line declares how the program is started, watched and ended.
 * @param configure declares how the connection works.
 * @return the connection.
 * @throws ValidationException if a setting is not valid, or the server is no program.
 * @since 2.3.0
 */
public fun connection(
    launcher: ProcessLauncher,
    scope: CoroutineScope,
    server: RemoteServer,
    line: ProcessLineSettingsBuilder.() -> Unit = {},
    configure: ConnectionSettingsBuilder.() -> Unit = {},
): Connection {
    val settings = settings(server.endpoint, line)
    val program = ProgramLine(launcher = launcher, scope = scope, settings = settings)
    return connection(line = program, name = server.name, configure = configure)
}

/**
 * Prepares a line to a program on this machine, for a connection of the application. The connection starts the program
 * by opening the line, and ends it by closing it.
 *
 * To end the program, the line closes its standard input, gives it [ProcessLineSettings.exitGrace] to exit by itself
 * and then has the launcher end it and everything it started. The same happens when the program closes its output, and
 * when it sends a message above [ProcessLineSettings.maxMessageBytes].
 *
 * @param launcher starts the program.
 * @param scope the scope the output of the program is read in; cancelling it ends the program.
 * @param program the program.
 * @param configure declares how the program is started, watched and ended.
 * @return the line.
 * @throws ValidationException if a setting is not valid.
 * @since 2.3.0
 */
public fun processLine(
    launcher: ProcessLauncher,
    scope: CoroutineScope,
    program: RemoteEndpoint.Process,
    configure: ProcessLineSettingsBuilder.() -> Unit = {},
): ServerLine = ProgramLine(launcher = launcher, scope = scope, settings = settings(program, configure))

private fun settings(endpoint: RemoteEndpoint, configure: ProcessLineSettingsBuilder.() -> Unit): ProcessLineSettings {
    val builder = ProcessLineSettingsBuilder(endpoint)
    builder.configure()
    return builder.build()
}
