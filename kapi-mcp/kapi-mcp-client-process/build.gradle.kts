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
        description = "Connections to servers of the Model Context Protocol that are programs on the own machine, " +
            "with kapi, the API toolkit of Davils: how they are started, watched and ended, for the JVM and " +
            "Kotlin/Native."
    }
}

dependencies {
    commonMainApi(project(":kapi-mcp:kapi-mcp-client"))
    commonMainApi(libs.knot.environment)
    commonMainApi(libs.knot.process)
}

val testConfigurations: Set<String> = setOf("commonUnitTestImplementation", "nativeTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.knot.testing.get()))
}

configurations.matching { configuration -> configuration.name == "jvmUnitTestImplementation" }.configureEach {
    dependencies.add(project.dependencies.project(mapOf("path" to ":kapi-mcp:kapi-mcp-server")))
}
