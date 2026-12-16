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
        description = "The specification core of kapi, the API toolkit of Davils: sources and resolvers of API " +
            "documents, located diagnostics, references, extensions and exact values, shared by OpenAPI, AsyncAPI " +
            "and JSON Schema, for the JVM, WebAssembly and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(libs.kore.core)
    commonMainApi(libs.kaml.core)
    commonMainApi(libs.kaml.document)
    commonMainApi(libs.kotlinx.coroutines.core)
    commonMainApi(libs.kotlinx.io.bytestring)
    commonMainImplementation(libs.krypt.primitive)
}
