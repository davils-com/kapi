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
    id("kapi.kotlin-library")
}

kreate {
    project {
        description = "Connections to foreign servers of the Model Context Protocol with kapi, the API toolkit of " +
            "Davils: over HTTP or a line of the application, with OAuth 2.1, pinned definitions and limits, as " +
            "contributions to a catalog, for the JVM, WebAssembly and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(project(":kapi-mcp:kapi-mcp-core"))
    commonMainApi(project(":kapi-runtime:kapi-runtime-client"))
    commonMainImplementation(project(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-core"))
    commonMainImplementation(project(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-client"))
}

val testConfigurations: Set<String> = setOf(
    "commonUnitTestImplementation",
    "wasmJsTestImplementation",
    "nativeTestImplementation",
)

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.ktor.client.mock.get()))
}

configurations.matching { configuration -> configuration.name.startsWith("jvmUnitTest") }.configureEach {
    exclude(group = "io.ktor", module = "ktor-server-content-negotiation")
    exclude(group = "io.ktor", module = "ktor-serialization-kotlinx-json")
    exclude(group = "io.ktor", module = "ktor-server-websockets")
}

configurations.matching { configuration -> configuration.name == "jvmUnitTestImplementation" }.configureEach {
    dependencies.add(project.dependencies.project(":kapi-mcp:kapi-mcp-server"))
    dependencies.add(project.dependencies.create(libs.mcp.sdk.server.get()))
    dependencies.add(project.dependencies.create(libs.ktor.server.cio.get()))
    dependencies.add(project.dependencies.create(libs.ktor.client.cio.get()))
}
