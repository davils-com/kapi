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
        description = "Servers of the Model Context Protocol on kapi, the API toolkit of Davils: an endpoint for " +
            "Ktor with authorization, sessions and limits, a server over standard input and output, and tools that " +
            "run the operations of the own API, for the JVM and Kotlin/Native."
    }
}

configurations.configureEach {
    exclude(group = "io.ktor", module = "ktor-server-content-negotiation")
    exclude(group = "io.ktor", module = "ktor-serialization-kotlinx-json")
}

dependencies {
    commonMainApi(project(":kapi-mcp:kapi-mcp-core"))
    commonMainApi(project(":kapi-mcp:kapi-mcp-operation"))
    commonMainApi(project(":kapi-runtime:kapi-runtime-server"))
    commonMainApi(libs.krypt.primitive)
    commonMainImplementation(project(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-core"))
    commonMainImplementation(project(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-server"))
    jvmMainCompileOnly(libs.kotlinx.collections.immutable)
}

val testConfigurations: Set<String> = setOf("commonUnitTestImplementation", "nativeTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.ktor.server.test.host.get()))
    dependencies.add(project.dependencies.create(libs.ktor.server.cio.get()))
}

configurations.matching { configuration -> configuration.name == "jvmUnitTestImplementation" }.configureEach {
    dependencies.add(project.dependencies.create(libs.mcp.sdk.client.get()))
    dependencies.add(project.dependencies.create(libs.ktor.client.cio.get()))
}
