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
    `java-platform`
    id("kapi.base")
    id("kapi.dependency-locking")
    id("kapi.git-hooks")
    id("kapi.publish")
}

val jvmSuffix = "-jvm"
val bomName: String = name
val unpublished: Set<String> = setOf("kapi-codegen", "kapi-mcp", "kapi-mcp-protocol", "kapi-runtime", "kapi-spec")
val jvmOnlyModules: Set<String> = setOf("kapi-codegen-core", "kapi-codegen-gradle", "kapi-runtime-server-tls")
val moduleNames: List<String> = rootProject.subprojects
    .map { module -> module.name }
    .filterNot { module -> module == bomName || module in unpublished }
val jvmArtifacts: List<String> = (moduleNames - jvmOnlyModules).map { module -> module + jvmSuffix }

jvmArtifacts.forEach { artifact -> dependencies.constraints.add("api", "$group:$artifact:$version") }

val bomCheck: TaskProvider<BomCheck> = tasks.register<BomCheck>("kapiBomCheck") {
    val pom = tasks.named<GenerateMavenPom>("generatePomFileForMavenPublication")
    pomFile = layout.file(pom.map { task -> task.destination })
    expected = moduleNames + jvmArtifacts
    dependsOn(pom)
}

tasks.named("check") {
    dependsOn(bomCheck)
}
