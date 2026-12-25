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

package com.davils.kapi.runtime.core.framing

import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

private const val DATA: String = "data"

private const val EVENT: String = "event"

private const val ID: String = "id"

private const val RETRY: String = "retry"

private const val MESSAGE: String = "message"

/**
 * Maps a [ServerSentEvent] to the JSON object that the `itemSchema` of OpenAPI 3.2 describes for a `text/event-stream`:
 * the fields `data`, `event` and `id` as strings and `retry` as an integer.
 *
 * The functions keep no state and are safe to call from any thread.
 *
 * @since 2.1.0
 */
@DavilsInternal
public object EventObjects {
    /**
     * Returns the event [item] describes.
     *
     * A field that is absent or `null` is left out of the event, and absent data is empty data, because a reader drops
     * an event without any. Fields an event does not have are ignored.
     *
     * @param item the object.
     * @return the event.
     * @throws IllegalArgumentException if [item] is no object, or a field holds what [ServerSentEvent] refuses.
     * @since 2.1.0
     */
    public fun eventOf(item: JsonElement): ServerSentEvent {
        val fields = requireNotNull(item as? JsonObject) { "An item of an event stream is an object of its fields" }
        val retry = fields[RETRY] as? JsonPrimitive
        return ServerSentEvent(
            data = textOf(fields[DATA]).orEmpty(),
            type = textOf(fields[EVENT]) ?: MESSAGE,
            id = textOf(fields[ID]),
            retry = retry?.longOrNull,
        )
    }

    /**
     * Returns the objects [event] may be, the most faithful one first.
     *
     * The type `message` is also the type of an event that names none, so such an event is first an object without
     * the field `event` and then one with it.
     *
     * @param event the event.
     * @return one object, or two for an event of the type `message`.
     * @since 2.1.0
     */
    public fun objectsOf(event: ServerSentEvent): List<JsonObject> {
        val unnamed = objectOf(event, type = null).takeIf { event.type == MESSAGE }
        return listOfNotNull(unnamed, objectOf(event, type = event.type))
    }

    private fun objectOf(event: ServerSentEvent, type: String?): JsonObject = buildJsonObject {
        type?.let { name -> put(key = EVENT, value = name) }
        event.id?.let { id -> put(key = ID, value = id) }
        event.retry?.let { milliseconds -> put(RETRY, milliseconds) }
        put(key = DATA, value = event.data)
    }

    private fun textOf(value: JsonElement?): String? {
        val structured = value?.takeUnless { element -> element is JsonPrimitive }
        val primitive = value as? JsonPrimitive
        return structured?.toString() ?: primitive?.contentOrNull
    }
}
