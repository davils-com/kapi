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
        description = "The server runtime of kapi, the API toolkit of Davils: a Ktor server plugin that mounts " +
            "generated services, reads and checks requests as a whole, negotiates content, streams, authorizes " +
            "callers, answers with problem details and serves WebSocket channels, for the JVM and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(project(":kapi-runtime:kapi-runtime-core"))
    commonMainApi(libs.ktor.server.core)
    commonMainApi(libs.ktor.server.websockets)
    commonMainApi(libs.ktor.server.sse)
    commonMainApi(libs.kollect.core)
    commonMainApi(libs.konfetti.core)
    commonMainApi(libs.krypt.jose)
    commonMainApi(libs.krypt.x509)
    commonMainApi(libs.kontinuity.cache)
    commonMainApi(libs.kontinuity.rate.limiter)
    commonMainImplementation(libs.kontinuity.bulkhead)
    constraints {
        add("commonMainApi", libs.kotlin.reflect)
    }
}

configurations.matching { configuration -> configuration.name == "jvmUnitTestImplementation" }.configureEach {
    dependencies.add(project.dependencies.create(libs.ktor.server.netty.get()))
}

val testConfigurations: Set<String> = setOf("commonUnitTestImplementation", "nativeTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.ktor.server.test.host.get()))
    dependencies.add(project.dependencies.create(libs.ktor.server.cio.get()))
}
