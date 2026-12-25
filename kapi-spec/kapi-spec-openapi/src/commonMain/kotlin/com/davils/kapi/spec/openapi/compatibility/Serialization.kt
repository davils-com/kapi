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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.openapi.model.parameter.Header
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.parameter.ParameterPlacement
import com.davils.kapi.spec.openapi.model.parameter.ParameterStyle

private val delimited: Set<ParameterStyle> = setOf(ParameterStyle.Form, ParameterStyle.Cookie)

internal data class Serialization(
    val mediaType: String?,
    val style: ParameterStyle?,
    val isExploded: Boolean,
    val isReservedAllowed: Boolean,
) {
    companion object {
        fun of(parameter: Parameter): Serialization {
            val style = parameter.style ?: styleOf(parameter.placement)
            val serialization = Serialization(
                mediaType = null,
                style = style,
                isExploded = parameter.isExploded ?: (style in delimited),
                isReservedAllowed = parameter.isReservedAllowed,
            )
            val content = parameter.content.keys.takeIf { parameter.schema == null }
            return content?.firstOrNull()?.let(::carrying) ?: serialization
        }

        fun of(header: Header): Serialization {
            val serialization = Serialization(
                mediaType = null,
                style = header.style ?: ParameterStyle.Simple,
                isExploded = header.isExploded == true,
                isReservedAllowed = false,
            )
            val content = header.content.keys.takeIf { header.schema == null }
            return content?.firstOrNull()?.let(::carrying) ?: serialization
        }

        private fun carrying(mediaType: String): Serialization = Serialization(
            mediaType = mediaType.lowercase(),
            style = null,
            isExploded = false,
            isReservedAllowed = false,
        )

        private fun styleOf(placement: ParameterPlacement): ParameterStyle = when (placement) {
            ParameterPlacement.Path, ParameterPlacement.Header -> ParameterStyle.Simple
            ParameterPlacement.Query, ParameterPlacement.Cookie, ParameterPlacement.QueryString -> ParameterStyle.Form
        }
    }
}
