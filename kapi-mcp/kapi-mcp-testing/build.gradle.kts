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
    id("kapi.serialization-library")
}

kreate {
    project {
        description = "Test support for the Model Context Protocol with kapi, the API toolkit of Davils: approvals " +
            "and audits that remember, a server that says what a test wants and endpoints served in memory, for the " +
            "JVM, WebAssembly and Kotlin/Native; never on a production class path."
    }
}

configurations.configureEach {
    exclude(group = "io.ktor", module = "ktor-server-content-negotiation")
    exclude(group = "io.ktor", module = "ktor-serialization-kotlinx-json")
}

dependencies {
    commonMainApi(project(":kapi-mcp:kapi-mcp-client"))
}

configurations.matching { configuration -> configuration.name == "jvmAndNativeMainApi" }.configureEach {
    dependencies.add(project.dependencies.project(mapOf("path" to ":kapi-mcp:kapi-mcp-server")))
}

configurations.matching { configuration -> configuration.name == "jvmAndNativeMainImplementation" }.configureEach {
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-debug")
    exclude(group = "org.fusesource.jansi", module = "jansi")
    dependencies.add(project.dependencies.create(libs.ktor.server.test.host.get()))
}
