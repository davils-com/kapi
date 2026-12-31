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
 * Tools of the Model Context Protocol from the operations of an OpenAPI document: their arguments, their schemas and
 * their call over a client of kapi or inside the server that serves them.
 */
@SuppressWarnings({"module", "requires-automatic", "requires-transitive-automatic"})
module com.davils.kapi.mcp.operation {
    requires transitive kotlin.stdlib;
    requires transitive kotlinx.io.bytestring;
    requires transitive kotlinx.serialization.json;
    requires transitive com.davils.kore.core;
    requires transitive com.davils.kapi.mcp.core;
    requires transitive com.davils.kapi.runtime.client;
    requires transitive com.davils.kapi.runtime.core;
    requires transitive com.davils.kapi.spec.schema;

    exports com.davils.kapi.mcp.operation;
    exports com.davils.kapi.mcp.operation.schema;
}
