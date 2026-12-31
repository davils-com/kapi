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

/**
 * Servers of the Model Context Protocol on kapi: an endpoint for Ktor with authorization, sessions and limits, a server
 * over standard input and output, and tools that run the operations of the own API.
 */
@SuppressWarnings({"module", "requires-automatic", "requires-transitive-automatic"})
module com.davils.kapi.mcp.server {
    requires transitive kotlin.stdlib;
    requires transitive kotlinx.coroutines.core;
    requires transitive kotlinx.io.core;
    requires transitive com.davils.kore.core;
    requires transitive com.davils.kapi.mcp.core;
    requires transitive com.davils.kapi.mcp.operation;
    requires transitive com.davils.kapi.runtime.core;
    requires transitive com.davils.kapi.runtime.server;
    requires transitive com.davils.krypt.primitive;
    requires com.davils.kapi.mcp.protocol.core;
    requires com.davils.kapi.mcp.protocol.server;
    requires com.davils.kapi.runtime.client;
    requires com.davils.krypt.core;
    requires io.ktor.client.core;
    requires io.ktor.server.core;
    requires io.ktor.server.sse;
    requires io.ktor.websockets;
    requires kotlinx.collections.immutable;
    requires kotlinx.io.bytestring;
    requires kotlinx.serialization.json;

    exports com.davils.kapi.mcp.server;
    exports com.davils.kapi.mcp.server.endpoint;
    exports com.davils.kapi.mcp.server.line;
    exports com.davils.kapi.mcp.server.operation;
}
