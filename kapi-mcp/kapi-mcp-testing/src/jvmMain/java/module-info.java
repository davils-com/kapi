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
 * Test support for the Model Context Protocol with kapi: approvals and audits that remember, a server that says what a
 * test wants, and endpoints that are served in memory. It is never on a production class path.
 */
@SuppressWarnings({"module", "requires-automatic", "requires-transitive-automatic"})
module com.davils.kapi.mcp.testing {
    requires transitive kotlin.stdlib;
    requires transitive kotlinx.coroutines.core;
    requires transitive kotlinx.serialization.json;
    requires transitive com.davils.kore.core;
    requires transitive com.davils.kapi.mcp.core;
    requires transitive com.davils.kapi.mcp.client;
    requires transitive com.davils.kapi.mcp.server;
    requires transitive com.davils.kapi.runtime.core;
    requires transitive com.davils.kapi.runtime.server;
    requires io.ktor.client.core;
    requires io.ktor.server.core;
    requires io.ktor.server.test.host;

    exports com.davils.kapi.mcp.testing.approval;
    exports com.davils.kapi.mcp.testing.audit;
    exports com.davils.kapi.mcp.testing.server;
}
