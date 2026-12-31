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

plugins {
    id("kapi.server-library")
}

kreate {
    project {
        description = "The conversations a server of the Model Context Protocol holds, on the official SDK, for the " +
            "JVM and Kotlin/Native. Internal to kapi, the API toolkit of Davils."
    }
}

configurations.configureEach {
    exclude(group = "io.ktor", module = "ktor-server-content-negotiation")
    exclude(group = "io.ktor", module = "ktor-serialization-kotlinx-json")
    exclude(group = "io.ktor", module = "ktor-server-websockets")
}

dependencies {
    commonMainApi(project(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-core"))
    commonMainImplementation(libs.mcp.sdk.server)
    constraints {
        add("commonMainImplementation", libs.ktor.server.core)
        add("commonMainImplementation", libs.ktor.server.sse)
        add("commonMainImplementation", libs.kotlin.reflect)
    }
}
