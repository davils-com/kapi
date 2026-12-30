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
        description = "What parts of an application contribute to the Model Context Protocol with kapi, the API " +
            "toolkit of Davils: tools, resources, prompts and foreign servers, the catalog that holds and serves " +
            "them, approvals, interceptors and the audit, for the JVM, WebAssembly and Kotlin/Native."
        coverage {
            instrumentation {
                excludedClasses.add("com.davils.kapi.mcp.core.plugin.*")
            }
        }
    }
}

dependencies {
    commonMainApi(libs.kore.core)
    commonMainApi(libs.kollect.core)
    commonMainApi(libs.konfetti.core)
    commonMainApi(libs.kotlinx.coroutines.core)
    commonMainApi(libs.kotlinx.io.bytestring)
    commonMainApi(libs.kotlinx.serialization.json)
    constraints {
        add("wasmJsMainImplementation", libs.kotlinx.atomicfu)
    }
}
