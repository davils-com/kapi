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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.CatalogSnapshot
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.server.Introduction
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.principal.Principal
import kotlinx.serialization.json.JsonObject

internal class Introductions(private val catalog: Catalog, private val profile: ServerProfile) {
    private val server: Party = Party(
        name = profile.name,
        version = profile.version,
        title = profile.title,
        icons = profile.icons,
    )

    val brief: Introduction = introductionOf(instructions = null)

    fun of(principal: Principal?): Introduction = introductionOf(instructionsFor(Caller(principal)))

    private fun introductionOf(instructions: String?): Introduction = Introduction(
        server = server,
        capabilities = capabilities,
        instructions = instructions,
        timeToLive = profile.timeToLive,
        isShared = profile.isShared,
    )

    private fun instructionsFor(caller: Caller): String? {
        val contributed = catalog.snapshotFor(caller).takeIf { profile.hasContributedInstructions }
        val texts = listOfNotNull(profile.instructions) + contributed?.let(::visibleIn).orEmpty()
        return texts.takeIf { found -> found.isNotEmpty() }?.joinToString("\n\n")
    }

    private fun visibleIn(snapshot: CatalogSnapshot): Collection<String> {
        val offers = snapshot.tools + snapshot.resources + snapshot.templates + snapshot.prompts
        val namespaces = offers.mapTo(mutableSetOf(), Offer<*>::namespace)
        return snapshot.instructions.filterKeys(namespaces::contains).values
    }

    private companion object {
        val capabilities: JsonObject = JsonObject(
            listOf("tools", "resources", "prompts", "completions").associateWith { JsonObject(emptyMap()) },
        )
    }
}
