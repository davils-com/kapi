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

package com.davils.kapi.runtime.xml.fixture

import kotlinx.serialization.Serializable

@Serializable
internal data class Reading(
    val amount: Double = 0.0,
    val ratio: Float? = null,
    val tiny: Byte = 0,
    val small: Short = 0,
    val count: Int = 0,
    val whole: Long = 0,
    val serial: ULong = 0u,
    val serials: List<ULong> = emptyList(),
    val parts: List<Double> = emptyList(),
    val size: UInt? = null,
    val port: UShort = 0u,
    val level: UByte = 0u,
)
