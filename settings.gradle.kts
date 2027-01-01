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

@file:Suppress("UnstableApiUsage")

pluginManagement {
    includeBuild("build-logic")

    repositories {
        val davilsReleases = maven("https://repo.davils.com/releases") {
            name = "DavilsReleases"
            mavenContent {
                releasesOnly()
            }
        }

        val davilsSnapshots = maven("https://repo.davils.com/snapshots") {
            name = "DavilsSnapshots"
            mavenContent {
                snapshotsOnly()
            }
        }

        exclusiveContent {
            forRepositories(davilsReleases, davilsSnapshots)

            filter {
                includeGroupAndSubgroups("com.davils")
            }
        }

        exclusiveContent {
            forRepository {
                gradlePluginPortal()
            }

            filter {
                includeModule("org.jetbrains.kotlinx", "kotlinx-benchmark-plugin")
                includeModule("io.kotest", "kotest-framework-plugin-gradle")
            }
        }

        mavenCentral()
    }
}

plugins {
    id("com.davils.kreate.settings") version "5.12.2"
}

pluginManagement.repositories {
    kreateSettings.localRepository(this)
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS

    repositories {
        val davilsReleases = maven("https://repo.davils.com/releases") {
            name = "DavilsReleases"
            mavenContent {
                releasesOnly()
            }
        }

        val davilsSnapshots = maven("https://repo.davils.com/snapshots") {
            name = "DavilsSnapshots"
            mavenContent {
                snapshotsOnly()
            }
        }

        val kreateLocal = kreateSettings.localRepository(this)

        exclusiveContent {
            forRepositories(*listOfNotNull(davilsReleases, davilsSnapshots, kreateLocal).toTypedArray())

            filter {
                includeGroupAndSubgroups("com.davils")
            }
        }

        exclusiveContent {
            forRepository {
                ivy("https://nodejs.org/dist") {
                    name = "Node.js"
                    patternLayout {
                        artifact("v[revision]/[artifact](-v[revision]-[classifier]).[ext]")
                    }
                    metadataSources {
                        artifact()
                    }
                }
            }

            filter {
                includeModule("org.nodejs", "node")
            }
        }

        exclusiveContent {
            forRepository {
                ivy("https://github.com/yarnpkg/yarn/releases/download") {
                    name = "Yarn"
                    patternLayout {
                        artifact("v[revision]/[artifact](-v[revision]).[ext]")
                    }
                    metadataSources {
                        artifact()
                    }
                }
            }

            filter {
                includeModule("com.yarnpkg", "yarn")
            }
        }

        kreateSettings.nativeToolchainRepository(this)

        mavenCentral()
    }
}

val allowedHosts: Set<String> = providers
    .gradleProperty("kapi.repository.hosts")
    .get()
    .split(",")
    .toSet()

val foreignHosts: Set<String> = (pluginManagement.repositories + dependencyResolutionManagement.repositories)
    .filterIsInstance<UrlArtifactRepository>()
    .mapNotNull { repository -> repository.url.host }
    .toSet() - allowedHosts

check(foreignHosts.isEmpty()) { "kapi.repository.hosts does not allow the repository hosts $foreignHosts" }

rootProject.name = "kapi"

include(":kapi-spec:kapi-spec-core")
include(":kapi-spec:kapi-spec-schema")
include(":kapi-spec:kapi-spec-openapi")
include(":kapi-spec:kapi-spec-asyncapi")
include(":kapi-spec:kapi-spec-testing")
include(":kapi-runtime:kapi-runtime-core")
include(":kapi-runtime:kapi-runtime-client")
include(":kapi-runtime:kapi-runtime-xml")
include(":kapi-runtime:kapi-runtime-yaml")
include(":kapi-runtime:kapi-runtime-server")
include(":kapi-runtime:kapi-runtime-server-ipc")
include(":kapi-runtime:kapi-runtime-server-tls")
include(":kapi-runtime:kapi-runtime-testing")
include(":kapi-mcp:kapi-mcp-core")
include(":kapi-mcp:kapi-mcp-operation")
include(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-core")
include(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-server")
include(":kapi-mcp:kapi-mcp-server")
include(":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-client")
include(":kapi-mcp:kapi-mcp-client")
include(":kapi-mcp:kapi-mcp-client-process")
include(":kapi-mcp:kapi-mcp-testing")
include(":kapi-codegen:kapi-codegen-core")
include(":kapi-codegen:kapi-codegen-gradle")
include(":kapi-bom")
