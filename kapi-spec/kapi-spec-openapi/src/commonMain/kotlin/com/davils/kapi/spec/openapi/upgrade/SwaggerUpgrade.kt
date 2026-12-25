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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.core.node.string
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.core.policy.ReadLimits
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.core.policy.WorkExhaustedException
import com.davils.kapi.spec.openapi.diagnostic.Findings
import com.davils.kapi.spec.openapi.overlay.NodeBudget
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated

private val consumed: Set<String> = setOf(
    Keys.SWAGGER,
    Keys.OPENAPI,
    Keys.INFO,
    SwaggerKeys.HOST,
    SwaggerKeys.BASE_PATH,
    SwaggerKeys.SCHEMES,
    SwaggerKeys.CONSUMES,
    SwaggerKeys.PRODUCES,
    Keys.PATHS,
    SwaggerKeys.DEFINITIONS,
    Keys.PARAMETERS,
    Keys.RESPONSES,
    SwaggerKeys.SECURITY_DEFINITIONS,
)

private const val GROWTH: Long = 4L

private val infoKeys: Set<String> = setOf(Keys.INFO)

internal class SwaggerUpgrade(
    private val findings: Findings,
    private val limits: ReadLimits,
    private val relocations: Relocations,
) {
    fun upgraded(document: LoadedDocument): LoadedDocument? {
        val root = (document.root as? YamlNode.Mapping)?.takeIf(::isSwagger) ?: return document
        val notes = UpgradeNotes(document, findings)
        notes.upgraded(root)
        relocations.upgraded(document.uri)
        val allowed = allowedFor(root)
        val result = isolated { rewritten(root = root, document = document, notes = notes, allowed = allowed) }
        val failure = result.exceptionOrNull()
        if (failure is WorkExhaustedException) notes.exceeded(root, allowed)
        val upgraded = result.getOrNull()
        val hasFailed = upgraded == null && failure !is WorkExhaustedException
        if (hasFailed) notes.failed(root)
        val rewritten = upgraded?.let { node -> LoadedDocument(document.text, node, document.source) }
        return rewritten?.takeUnless { notes.isExceeded }
    }

    private fun rewritten(
        root: YamlNode.Mapping,
        document: LoadedDocument,
        notes: UpgradeNotes,
        allowed: Long,
    ): YamlNode {
        val reviewed = SwaggerReview(notes, WorkBudget(allowed)).reviewed(root)
        val context = UpgradeContext(reviewed, notes, WorkBudget(allowed)) { list, positions ->
            relocations.moved(document.uri, list, positions)
        }
        val upgraded = rootOf(reviewed, context)
        if (NodeBudget.count(upgraded, allowed) > allowed) notes.exceeded(root, allowed)
        return upgraded
    }

    private fun allowedFor(root: YamlNode): Long {
        val nodes = NodeBudget.count(root, limits.maximumNodes)
        return (GROWTH * nodes + limits.maximumAliasExpansion).coerceAtMost(limits.maximumNodes)
    }

    private fun isSwagger(root: YamlNode.Mapping): Boolean = root[Keys.SWAGGER].string() == SwaggerKeys.VERSION

    private fun rootOf(root: YamlNode, context: UpgradeContext): YamlNode.Mapping {
        val schemes = Trees.texts(root[SwaggerKeys.SCHEMES]).orEmpty()
        val version = Trees.entries(Keys.OPENAPI to Trees.textOf(SwaggerKeys.UPGRADED_VERSION))
        val body = Trees.entries(
            Keys.SERVERS to context.servers.ofDocument(schemes),
            Keys.PATHS to root[Keys.PATHS]?.let { paths -> pathsOf(paths, PathUpgrade(context)) },
            Keys.COMPONENTS to ComponentUpgrade(context).upgraded(root),
        )
        val entries = buildList {
            addAll(version)
            addAll(Trees.only(root, infoKeys))
            addAll(body)
            addAll(Trees.without(root, consumed))
        }
        return Trees.mappingAt(root, entries)
    }

    private fun pathsOf(paths: YamlNode, upgrade: PathUpgrade): YamlNode = Trees.keyed(paths) { path, item ->
        upgrade.upgraded(Located(item, JsonPointer.of(Keys.PATHS, path)))
    }
}
