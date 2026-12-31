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
        description = "Tools of the Model Context Protocol from the operations of an OpenAPI document: their " +
            "arguments, their schemas and their call over a client of kapi or inside the server that serves them, " +
            "for the JVM, WebAssembly and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(project(":kapi-mcp:kapi-mcp-core"))
    commonMainApi(project(":kapi-runtime:kapi-runtime-client"))
    commonMainApi(project(":kapi-spec:kapi-spec-schema"))
}

val testConfigurations: Set<String> = setOf(
    "commonUnitTestImplementation",
    "wasmJsTestImplementation",
    "nativeTestImplementation",
)

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.ktor.client.mock.get()))
}
