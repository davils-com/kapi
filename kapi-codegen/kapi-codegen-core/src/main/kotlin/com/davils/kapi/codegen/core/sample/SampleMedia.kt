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

package com.davils.kapi.codegen.core.sample

import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.sample.plan.SampleValue

private const val SAMPLE: String = "x-sample"

private val usual: List<String> = listOf(
    "application/octet-stream",
    "application/problem+json",
    "application/problem+xml",
    "text/plain",
    "image/png",
    "audio/mpeg",
    "video/mp4",
    "font/woff2",
)

internal object SampleMedia {
    fun of(range: String): SampleValue.Media {
        val known = usual.firstOrNull { type -> MediaTypes.holds(range, type) }
        return SampleValue.Media(known ?: MediaTypes.essenceOf(range).replace(oldValue = "*", newValue = SAMPLE))
    }
}
