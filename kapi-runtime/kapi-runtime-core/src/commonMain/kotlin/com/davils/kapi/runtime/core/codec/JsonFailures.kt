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

@file:OptIn(DavilsInternal::class, ExperimentalSerializationApi::class)

package com.davils.kapi.runtime.core.codec

import com.davils.kapi.runtime.core.codec.internal.UnreadableException
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.MissingFieldException

private const val UNREADABLE: String = "The content cannot be read as what was expected"

private const val EXCERPT: String = "\nJSON input: "

private const val PATH: String = " at path: "

private const val ROOT: Char = '$'

private val offset: Regex = Regex("^Unexpected JSON token at offset ([0-9]+)")

/**
 * Says why JSON could not be read without quoting it.
 *
 * The message of a parser quotes the content, which comes from a peer and may hold credentials, so only what names the
 * place of the failure is taken from it: the offset, the path and the names of the fields that are missing.
 *
 * @since 2.1.0
 */
@DavilsInternal
public object JsonFailures {
    /**
     * Returns the reason of [failure].
     *
     * @param failure what the parser or a serializer threw.
     * @param unreadable what is said when no field is missing.
     * @return the reason, one line that quotes no value of the content.
     * @since 2.1.0
     */
    public fun reasonOf(failure: Throwable, unreadable: String = UNREADABLE): String {
        val known = failure as? UnreadableException
        return known?.reason ?: described(failure, unreadable)
    }

    private fun described(failure: Throwable, unreadable: String): String {
        val message = failure.message.orEmpty()
        val missing = (failure as? MissingFieldException)?.missingFields.orEmpty()
        val place = listOfNotNull(offsetOf(message), pathOf(message))
        val what = unreadable.takeIf { missing.isEmpty() } ?: "The content lacks ${missing.joinToString()}"
        return (listOf(what) + place).joinToString(" ")
    }

    private fun offsetOf(message: String): String? {
        val position = offset.find(message)?.groupValues
        return position?.let { [_, digits] -> "at offset $digits" }
    }

    private fun pathOf(message: String): String? {
        val described = message.substringBefore(EXCERPT)
        val path = described.substringAfterLast(PATH, missingDelimiterValue = "").substringBefore('\n')
        return path.takeIf { found -> found.startsWith(ROOT) }?.let { found -> "at path ${SafeText.text(found)}" }
    }
}
