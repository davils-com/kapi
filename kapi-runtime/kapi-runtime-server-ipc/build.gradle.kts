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
        description = "The bridge of the kapi server to local connections of Konnect: the process on the other side " +
            "of a Unix domain socket or a Windows named pipe becomes the verified peer identity of a request, for the " +
            "JVM and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(project(":kapi-runtime:kapi-runtime-server"))
    commonMainApi(libs.konnect.ipc.server)
}

val testConfigurations: Set<String> = setOf("commonUnitTestImplementation", "nativeTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.ktor.server.test.host.get()))
}
