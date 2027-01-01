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

import com.davils.kreate.assurance.ReportFormat
import com.davils.kreate.assurance.Severity
import java.time.Duration

plugins {
    id("kapi.base")
}

val isRoot: Boolean = path == ":"

val repositoryHosts: Set<String> = providers
    .gradleProperty("kapi.repository.hosts")
    .get()
    .split(",")
    .toSet()

kreate {
    assurance {
        enabled = true
        runOnCheck = true
        reportOnly = false
        failOn = Severity.UNKNOWN
        minSeverity = Severity.UNKNOWN
        forbidIgnoreOf = setOf(Severity.CRITICAL, Severity.HIGH)
        internalGroups = setOf("com.davils")
        maxAdvisoryAge = Duration.ofDays(1)
        reuseVerdictFor = Duration.ofHours(1)

        ignore("LOW_SCORECARD") {
            reason = "JetBrains' nullability annotations, which kotlinx-coroutines brings along, carry no runtime code."
            module = "org.jetbrains:annotations"
            expires = "2027-05-16"
        }

        baseline {
            maxSeverity = Severity.LOW
            failOnStale = true
        }

        advisories {
            enabled = true
        }

        inspection {
            enabled = true
            failOnRisk = true
        }

        trust {
            enabled = true
            includeBuildscript = true
        }

        confusion {
            enabled = true
            includeBuildscript = true
        }

        dependencyPolicy {
            enabled = true
            forbidDynamicVersions = true
            forbidChangingVersions = true
            requireLocking = true
            requireVerification = true
            allowedRepositoryHosts = repositoryHosts
            checkOutdated = true
            maxMajorBehind = 0
        }

        workspace {
            enabled = true
            alignVersions = true
        }

        aggregate {
            enabled = isRoot
            members = setOf(
                ":",
                ":kapi-spec:kapi-spec-core",
                ":kapi-spec:kapi-spec-schema",
                ":kapi-spec:kapi-spec-openapi",
                ":kapi-spec:kapi-spec-asyncapi",
                ":kapi-spec:kapi-spec-testing",
                ":kapi-runtime:kapi-runtime-core",
                ":kapi-runtime:kapi-runtime-client",
                ":kapi-runtime:kapi-runtime-xml",
                ":kapi-runtime:kapi-runtime-yaml",
                ":kapi-runtime:kapi-runtime-server",
                ":kapi-runtime:kapi-runtime-server-ipc",
                ":kapi-runtime:kapi-runtime-server-tls",
                ":kapi-runtime:kapi-runtime-testing",
                ":kapi-mcp:kapi-mcp-core",
                ":kapi-mcp:kapi-mcp-operation",
                ":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-core",
                ":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-server",
                ":kapi-mcp:kapi-mcp-server",
                ":kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-client",
                ":kapi-mcp:kapi-mcp-client",
                ":kapi-mcp:kapi-mcp-client-process",
                ":kapi-mcp:kapi-mcp-testing",
                ":kapi-codegen:kapi-codegen-core",
                ":kapi-codegen:kapi-codegen-gradle",
            )
        }

        reports {
            formats = ReportFormat.entries.toSet()
            ingestQuality = true
        }
    }
}
