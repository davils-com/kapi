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

package com.davils.kapi.mcp.testing.server

/**
 * Returns a server that answers as the test says, for code that talks to foreign servers.
 *
 * ```kotlin
 * val server = fakeServer {
 *     tools("""{"name":"echo","inputSchema":{"type":"object"}}""")
 *     answers("hello")
 * }
 * val connection = connection(server, name = "fake")
 * ```
 *
 * @param configure declares what the server says.
 * @return the server, which is the line of a connection.
 * @since 2.3.0
 */
public fun fakeServer(configure: FakeServerBuilder.() -> Unit = {}): FakeServer {
    val builder = FakeServerBuilder()
    builder.configure()
    return FakeServer(builder)
}
