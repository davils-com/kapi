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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.wire.NeverNull
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind

private const val FREE_FORM: String = "kotlinx.serialization.json.Json"

private val scalars: Map<SerialKind, ValueKind> = mapOf(
    PrimitiveKind.BYTE to ValueKind.Integer(String::toByteOrNull),
    PrimitiveKind.SHORT to ValueKind.Integer(String::toShortOrNull),
    PrimitiveKind.INT to ValueKind.Integer(String::toIntOrNull),
    PrimitiveKind.LONG to ValueKind.Integer(String::toLongOrNull),
    PrimitiveKind.FLOAT to ValueKind.Real,
    PrimitiveKind.DOUBLE to ValueKind.Real,
    PrimitiveKind.BOOLEAN to ValueKind.Flag,
)

private val unsigned: Map<String, ValueKind> = mapOf(
    "kotlin.UByte" to ValueKind.Integer(String::toUByteOrNull),
    "kotlin.UShort" to ValueKind.Integer(String::toUShortOrNull),
    "kotlin.UInt" to ValueKind.Integer(String::toUIntOrNull),
    "kotlin.ULong" to ValueKind.Integer(String::toULongOrNull),
)

private val elements: Map<SerialKind, Int> = mapOf(StructureKind.LIST to 0, StructureKind.MAP to 1)

internal sealed interface ValueKind {
    data class Integer(val parse: (String) -> Any?) : ValueKind

    data object Real : ValueKind

    data object Flag : ValueKind

    data object FreeForm : ValueKind

    data object Other : ValueKind

    class Structure(private val descriptor: SerialDescriptor) : ValueKind {
        private val shared: ValueKind? by lazy(LazyThreadSafetyMode.NONE) {
            elements[descriptor.kind]?.let { index -> of(descriptor.getElementDescriptor(index)) }
        }

        fun item(): ValueKind = shared ?: Other

        fun member(name: String): ValueKind = shared ?: named(name)

        fun isNullRefused(name: String): Boolean {
            val index = indexOf(name).takeIf { shared == null }
            val marks = index?.let(descriptor::getElementAnnotations).orEmpty()
            return marks.any { mark -> mark is NeverNull }
        }

        private fun named(name: String): ValueKind =
            indexOf(name)?.let { found -> of(descriptor.getElementDescriptor(found)) } ?: Other

        private fun indexOf(name: String): Int? =
            descriptor.getElementIndex(name).takeIf { index -> index in 0 until descriptor.elementsCount }
    }

    companion object {
        fun of(descriptor: SerialDescriptor): ValueKind {
            var inner = descriptor
            while (inner.isInline && nameOf(inner) !in unsigned) inner = inner.getElementDescriptor(0)
            val name = nameOf(inner)
            val structure = inner.takeIf { found -> found.kind is StructureKind }?.let(::Structure)
            val freeForm = FreeForm.takeIf { name.startsWith(FREE_FORM) }
            return freeForm ?: unsigned[name] ?: scalars[inner.kind] ?: structure ?: Other
        }

        private fun nameOf(descriptor: SerialDescriptor): String = descriptor.serialName.removeSuffix("?")
    }
}
