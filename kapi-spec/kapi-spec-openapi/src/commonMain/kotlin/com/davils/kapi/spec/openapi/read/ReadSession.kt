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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.openapi.read

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.load.DocumentLoader
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.core.policy.WorkExhaustedException
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.ReaderConfiguration
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.openapi.StructureCheck
import com.davils.kapi.spec.openapi.Version
import com.davils.kapi.spec.openapi.diagnostic.Findings
import com.davils.kapi.spec.openapi.load.loaderOf
import com.davils.kapi.spec.openapi.overlay.OverlayAction
import com.davils.kapi.spec.openapi.overlay.OverlayApplication
import com.davils.kapi.spec.openapi.overlay.OverlayReader
import com.davils.kapi.spec.openapi.read.reference.TargetResolver
import com.davils.kapi.spec.openapi.read.security.SecurityNames
import com.davils.kapi.spec.openapi.structure.OfficialSchemas
import com.davils.kapi.spec.openapi.structure.StructureValidation
import com.davils.kapi.spec.openapi.upgrade.Relocations
import com.davils.kapi.spec.openapi.validation.DocumentRules
import com.davils.kapi.spec.openapi.validation.RuleScope
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class ReadSession(
    private val configuration: ReaderConfiguration,
    private val schemas: OfficialSchemas,
    private val source: Source,
    private val overlays: List<Source>,
) {
    private val findings: Findings = Findings(configuration.severities, configuration.limits.maximumDiagnostics)

    private val budget: WorkBudget = WorkBudget(configuration.limits)

    private val relocations: Relocations = Relocations()

    private val loader: DocumentLoader = loaderOf(
        configuration = configuration,
        findings = findings,
        source = source,
        budget = budget,
        relocations = relocations,
    )

    private var partial: Document? = null

    suspend fun run(): Reading = try {
        complete()
    } catch (exhausted: WorkExhaustedException) {
        val place = Location(source.uri, JsonPointer.ROOT)
        findings.report(DiagnosticCodes.LIMIT_NODES, exhausted.message.orEmpty(), place)
        outcome(partial)
    }

    private suspend fun complete(): Reading {
        val root = loader.root()?.let { loaded -> overlaid(loaded) }
        val version = root?.let { loaded -> VersionReader(loaded, findings).read() }
        val document = version?.let { known -> read(root, known) }
        return outcome(document)
    }

    private suspend fun overlaid(document: LoadedDocument): LoadedDocument {
        if (overlays.isEmpty()) return document
        val actions = overlays.flatMap { overlay -> actionsOf(overlay) }
        val root = OverlayApplication(findings, configuration.limits, budget).applied(document.root, actions)
        val applied = LoadedDocument(document.text, root, document.source)
        loader.replace(applied)
        return applied
    }

    private suspend fun actionsOf(overlay: Source): List<OverlayAction> {
        val loaded = loader.overlay(overlay) ?: return emptyList()
        return OverlayReader(loaded, findings).actions()
    }

    private suspend fun read(root: LoadedDocument, version: Version): Document {
        val scope = ReadScope(
            configuration = configuration,
            family = version.family,
            findings = findings,
            budget = budget,
            securitySchemes = SecurityNames.of(root.root),
        )
        currentCoroutineContext().ensureActive()
        val cursor = Cursor(scope = scope, document = root, place = Place.ROOT, node = root.root)
        val builder = DocumentReader.fill(cursor, version)
        builder.targets.putAll(TargetResolver(scope, loader, relocations).resolve())
        currentCoroutineContext().ensureActive()
        val document = builder.build()
        partial = document
        val rules = RuleScope(
            document = document,
            limits = configuration.limits,
            findings = findings,
            documents = loader.documents,
            budget = budget,
            baseOf = scope::baseOf,
        )
        DocumentRules.check(rules)
        currentCoroutineContext().ensureActive()
        if (configuration.structure == StructureCheck.ReaderAndOfficialSchema) {
            StructureValidation(findings = findings, document = root, family = version.family).check(schemas)
        }
        return document
    }

    private fun outcome(document: Document?): Reading {
        val diagnostics = findings.sorted(loader.order)
        val sources = (loader.documents + loader.overlays).map(LoadedDocument::source)
        val invalid = document?.takeIf { findings.hasErrors }
        val refused = invalid?.let { partial -> Reading.Invalid(partial, diagnostics, sources) }
        val read = document?.let { complete -> Reading.Read(complete, diagnostics, sources) }
        return refused ?: read ?: Reading.Malformed(diagnostics, sources)
    }
}
