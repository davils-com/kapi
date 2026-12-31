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

package com.davils.kapi.codegen.core.launch

import com.davils.kore.core.annotation.DavilsInternal
import java.nio.file.Path

/**
 * What the Gradle plugin of kapi asks the generator to do in its isolated worker: one document, its overlays, the
 * options of the generation and where every output goes.
 *
 * @property specification the document to read.
 * @property root the folder the document and every document it references must stay inside.
 * @property overlays the overlays to apply, in order.
 * @property commonKotlin the folder for the Kotlin that runs on every platform, such as models and clients.
 * @property jvmAndNativeKotlin the folder for the Kotlin that runs on the JVM and Kotlin/Native, such as servers and
 * mocks.
 * @property resources the folder for resources, such as the provenance of the generation.
 * @property report the JSON report of the run.
 * @property sarif the SARIF 2.1.0 log of the diagnostics, for code scanning.
 * @property packageName the package of the generated code.
 * @property apiName the name of the API, such as `Petstore`.
 * @property typePrefix the prefix of every generated type; empty by default.
 * @property artifacts the names of the artifacts to generate, such as `Models` and `Client`.
 * @property visibility the name of the visibility of the generated code, `Public` or `Internal`.
 * @property generatorVersion the version of kapi that generates, for a generator that does not name its own.
 * @property acknowledgements the codes of warnings the build accepts, each with its reason. A code of the reader that
 * a severity policy may downgrade turns its errors into warnings here, so the build may accept those as well.
 * @property kind the specification the document follows; OpenAPI by default. An AsyncAPI document takes no overlays.
 * @property baseline the earlier version of the document that a comparison checks [specification] against, inside
 * [root], or `null` for a generation or a lint.
 * @property breaking for whom a change must not break, `Clients`, `Providers` or `Both`; `Clients` by default.
 * @property project the folder of the root project, or `null` when the locations of the SARIF log are relative to
 * [root].
 * @property toolSelection the name of the selection of the operations that become tools, `Marked`, `ReadOnly` or
 * `All`; `Marked` by default.
 * @since 1.0.0
 */
@DavilsInternal
public class LaunchRequest private constructor(
    public val specification: Path,
    public val root: Path,
    public val overlays: List<Path>,
    public val commonKotlin: Path,
    public val jvmAndNativeKotlin: Path,
    public val resources: Path,
    public val report: Path,
    public val sarif: Path,
    public val packageName: String,
    public val apiName: String,
    public val typePrefix: String,
    public val artifacts: Set<String>,
    public val visibility: String,
    public val generatorVersion: String,
    public val acknowledgements: Map<String, String>,
    public val kind: LaunchKind,
    public val baseline: Path?,
    public val breaking: String,
    public val project: Path?,
    public val toolSelection: String,
) {
    /**
     * Creates a request whose locations are relative to [root].
     *
     * @since 1.0.0
     */
    public constructor(
        specification: Path,
        root: Path,
        overlays: List<Path>,
        commonKotlin: Path,
        jvmAndNativeKotlin: Path,
        resources: Path,
        report: Path,
        sarif: Path,
        packageName: String,
        apiName: String,
        typePrefix: String,
        artifacts: Set<String>,
        visibility: String,
        generatorVersion: String,
        acknowledgements: Map<String, String>,
        kind: LaunchKind = LaunchKind.OpenApi,
        baseline: Path? = null,
        breaking: String = "Clients",
    ) : this(
        specification = specification,
        root = root,
        overlays = overlays,
        commonKotlin = commonKotlin,
        jvmAndNativeKotlin = jvmAndNativeKotlin,
        resources = resources,
        report = report,
        sarif = sarif,
        packageName = packageName,
        apiName = apiName,
        typePrefix = typePrefix,
        artifacts = artifacts,
        visibility = visibility,
        generatorVersion = generatorVersion,
        acknowledgements = acknowledgements,
        kind = kind,
        baseline = baseline,
        breaking = breaking,
        project = null,
        toolSelection = "Marked",
    )

    /**
     * Places the request in the folder of the root project, which the locations of the SARIF log then start from.
     *
     * @param project the folder of the root project.
     * @return a copy of this request with [project].
     * @since 2.1.0
     */
    public fun within(project: Path): LaunchRequest = changed(project = project, toolSelection = toolSelection)

    /**
     * Chooses the operations that become tools of the Model Context Protocol, for the artifact `Tools`.
     *
     * @param toolSelection the name of the selection, `Marked`, `ReadOnly` or `All`.
     * @return a copy of this request with [toolSelection].
     * @since 2.3.0
     */
    public fun offering(toolSelection: String): LaunchRequest =
        changed(project = project, toolSelection = toolSelection)

    private fun changed(project: Path?, toolSelection: String): LaunchRequest = LaunchRequest(
        specification = specification,
        root = root,
        overlays = overlays,
        commonKotlin = commonKotlin,
        jvmAndNativeKotlin = jvmAndNativeKotlin,
        resources = resources,
        report = report,
        sarif = sarif,
        packageName = packageName,
        apiName = apiName,
        typePrefix = typePrefix,
        artifacts = artifacts,
        visibility = visibility,
        generatorVersion = generatorVersion,
        acknowledgements = acknowledgements,
        kind = kind,
        baseline = baseline,
        breaking = breaking,
        project = project,
        toolSelection = toolSelection,
    )

    override fun toString(): String = "LaunchRequest($kind, $specification, $packageName, $apiName, $artifacts)"
}
