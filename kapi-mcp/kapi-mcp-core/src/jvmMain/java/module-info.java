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
 * What parts of an application contribute to the Model Context Protocol: tools, resources, prompts and foreign servers,
 * and the catalog that holds and serves them.
 */
@SuppressWarnings({"module", "requires-automatic", "requires-transitive-automatic"})
module com.davils.kapi.mcp.core {
    requires transitive kotlin.stdlib;
    requires transitive kotlinx.coroutines.core;
    requires transitive kotlinx.io.bytestring;
    requires transitive kotlinx.serialization.json;
    requires transitive com.davils.kollect.core;
    requires transitive com.davils.konfetti.core;
    requires transitive com.davils.kore.core;

    exports com.davils.kapi.mcp.core;
    exports com.davils.kapi.mcp.core.approval;
    exports com.davils.kapi.mcp.core.audit;
    exports com.davils.kapi.mcp.core.call;
    exports com.davils.kapi.mcp.core.catalog;
    exports com.davils.kapi.mcp.core.completion;
    exports com.davils.kapi.mcp.core.content;
    exports com.davils.kapi.mcp.core.prompt;
    exports com.davils.kapi.mcp.core.remote;
    exports com.davils.kapi.mcp.core.reply;
    exports com.davils.kapi.mcp.core.resource;
    exports com.davils.kapi.mcp.core.telemetry;
    exports com.davils.kapi.mcp.core.tool;
}
