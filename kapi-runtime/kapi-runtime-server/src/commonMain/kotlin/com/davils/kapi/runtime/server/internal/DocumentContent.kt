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

package com.davils.kapi.runtime.server.internal

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val ADDITIONAL: String = "additionalOperations"

private const val COMPONENTS: String = "components"

private const val NAME: String = "name"

private const val PATHS: String = "paths"

private const val TAGS: String = "tags"

private const val SEPARATOR: String = "/"

private val described: Set<String> = setOf("summary", "description")

@Serializable
internal class DocumentContent(
    val document: JsonObject,
    val operations: Map<String, DocumentOperation>,
    val uses: Map<String, List<String>>,
) {
    fun reducedTo(names: Set<String>): JsonObject {
        val chosen = operations.filterKeys { name -> name in names }.values
        val reached = reachedFrom(chosen.flatMap(DocumentOperation::uses))
        val components = components(reached)
        val tags = tags(reached)
        val sections = mapOf(PATHS to paths(chosen), COMPONENTS to components, TAGS to tags)
        val emptied = setOfNotNull(COMPONENTS.takeIf { components.isEmpty() }, TAGS.takeIf { tags.isEmpty() })
        return JsonObject(document.mapValues { [key, member] -> sections[key] ?: member } - emptied)
    }

    private fun reachedFrom(used: List<String>): Set<String> {
        val reached = OrderedSet(used)
        val pending = ArrayDeque(used)
        while (pending.isNotEmpty()) {
            val further = uses[pending.removeFirst()].orEmpty()
            pending += further.filter(reached::add)
        }
        return reached
    }

    private fun paths(chosen: Collection<DocumentOperation>): JsonObject {
        val all = operations.values.groupBy(DocumentOperation::path)
        val kept = chosen.groupBy(DocumentOperation::path)
        val items = document[PATHS]?.jsonObject.orEmpty().filterKeys { path -> path in kept }
        return JsonObject(
            items.mapValues { [path, item] ->
                pathItem(item.jsonObject, all = all.getValue(path), kept = kept.getValue(path))
            },
        )
    }

    private fun pathItem(item: JsonObject, all: List<DocumentOperation>, kept: List<DocumentOperation>): JsonObject {
        val dropped = all.map(DocumentOperation::member) - kept.map(DocumentOperation::member).toSet()
        val untold = described.takeIf { kept.size < all.size }.orEmpty()
        val names = kept.mapNotNull(DocumentOperation::additional)
        val members = item - dropped.toSet() - untold
        val reduced = members.mapValues { [key, member] ->
            member.takeUnless { key == ADDITIONAL }
                ?: JsonObject(member.jsonObject.filterKeys { method -> method in names })
        }
        return JsonObject(reduced)
    }

    private fun components(reached: Set<String>): JsonObject {
        val sections = document[COMPONENTS]?.jsonObject.orEmpty()
        val kept = sections.mapValues { [section, members] ->
            JsonObject(members.jsonObject.filterKeys { name -> section + SEPARATOR + name in reached })
        }
        return JsonObject(kept.filterValues { section -> section.isNotEmpty() })
    }

    private fun tags(reached: Set<String>): JsonArray {
        val declared = document[TAGS]?.jsonArray.orEmpty()
        return JsonArray(
            declared.filter { tag ->
                val name = tag.jsonObject.getValue(NAME).jsonPrimitive
                TAGS + SEPARATOR + name.content in reached
            },
        )
    }
}
