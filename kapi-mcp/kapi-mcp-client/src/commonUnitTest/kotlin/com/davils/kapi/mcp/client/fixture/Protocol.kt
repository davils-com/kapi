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

package com.davils.kapi.mcp.client.fixture

internal const val STATELESS: String = "2026-07-28"

internal const val OLDER: String = "2025-06-18"

internal const val DISCOVER: String = "server/discover"

internal const val INITIALIZE: String = "initialize"

internal const val INITIALIZED: String = "notifications/initialized"

internal const val LIST: String = "tools/list"

internal const val CALL: String = "tools/call"

internal const val READ: String = "resources/read"

internal const val LIST_PROMPTS: String = "prompts/list"

internal const val VERSION_FIELD: String = "MCP-Protocol-Version"

internal const val METHOD_FIELD: String = "Mcp-Method"

internal const val SESSION_FIELD: String = "Mcp-Session-Id"

internal const val SESSION: String = "s-1"

private const val EVERYTHING: String = """{"tools":{},"resources":{},"prompts":{},"completions":{}}"""

internal const val GREETED: String =
    """{"protocolVersion":"$OLDER","capabilities":$EVERYTHING,"serverInfo":{"name":"notes","version":"1"}}"""

internal fun discovered(capabilities: String = EVERYTHING, instructions: String = "Be brief."): String =
    """{"resultType":"complete","supportedVersions":["$STATELESS"],"capabilities":$capabilities,""" +
        """"instructions":"$instructions","ttlMs":0,"cacheScope":"private",""" +
        """"_meta":{"io.modelcontextprotocol/serverInfo":{"name":"notes","version":"2","title":"Notes"}}}"""

internal fun noteOf(name: String, params: String = "{}"): String =
    """data: {"jsonrpc":"2.0","method":"notifications/$name","params":$params}"""
