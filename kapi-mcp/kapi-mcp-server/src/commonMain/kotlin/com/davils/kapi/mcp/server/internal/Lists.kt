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

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.CatalogSnapshot
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.protocol.core.json.DefinitionJson
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.ParamsReader
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal class Lists(private val catalog: Catalog, profile: ServerProfile, private val freshness: Freshness) {
    private val pageSize: Int = profile.pageSize

    fun tools(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        listed(inquiry = inquiry, member = "tools", write = DefinitionJson::tool, offersOf = CatalogSnapshot::tools)

    fun resources(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> = listed(
        inquiry = inquiry,
        member = "resources",
        write = DefinitionJson::resource,
        offersOf = CatalogSnapshot::resources,
    )

    fun templates(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> = listed(
        inquiry = inquiry,
        member = "resourceTemplates",
        write = DefinitionJson::template,
        offersOf = CatalogSnapshot::templates,
    )

    fun prompts(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> = listed(
        inquiry = inquiry,
        member = "prompts",
        write = DefinitionJson::prompt,
        offersOf = CatalogSnapshot::prompts,
    )

    private fun <D : Any> listed(
        inquiry: Inquiry,
        member: String,
        write: (Offer<D>) -> JsonObject,
        offersOf: (CatalogSnapshot) -> List<Offer<D>>,
    ): Outcome<JsonObject, ProtocolFailure> {
        val start = ParamsReader.cursor(inquiry.params).flatMap(Cursors::nameOf)
        return start.map { after ->
            val offers = offersOf(catalog.snapshotFor(inquiry.caller))
            val rest = offers.dropWhile { offer -> after != null && offer.name <= after }
            freshness.stamped(pageOf(member, rest, write), inquiry)
        }
    }

    private fun <D : Any> pageOf(member: String, rest: List<Offer<D>>, write: (Offer<D>) -> JsonObject): JsonObject =
        buildJsonObject {
            val page = rest.take(pageSize)
            put(member, JsonArray(page.map(write)))
            if (rest.size > page.size) put("nextCursor", JsonPrimitive(Cursors.after(page.last().name)))
        }
}
