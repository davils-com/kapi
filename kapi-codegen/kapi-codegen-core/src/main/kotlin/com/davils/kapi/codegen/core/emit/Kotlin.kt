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

package com.davils.kapi.codegen.core.emit

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.MemberName

internal object Kotlin {
    const val GENERATOR: String = "kapi"

    private const val WIRE: String = "com.davils.kapi.runtime.core.wire"

    private const val SERIALIZATION: String = "kotlinx.serialization"

    private const val JSON: String = "kotlinx.serialization.json"

    private const val VALIDATION: String = "com.davils.kapi.runtime.core.validation"

    private const val BYTES: String = "kotlinx.io.bytestring"

    val serializable: ClassName = ClassName(SERIALIZATION, "Serializable")

    val serialName: ClassName = ClassName(SERIALIZATION, "SerialName")

    val encodeDefault: ClassName = ClassName(SERIALIZATION, "EncodeDefault")

    val keepGeneratedSerializer: ClassName = ClassName(SERIALIZATION, "KeepGeneratedSerializer")

    val transient: ClassName = ClassName(SERIALIZATION, "Transient")

    val experimentalSerialization: ClassName = ClassName(SERIALIZATION, "ExperimentalSerializationApi")

    val optIn: ClassName = ClassName("kotlin", "OptIn")

    val jsonElement: ClassName = ClassName(JSON, "JsonElement")

    val jsonObject: ClassName = ClassName(JSON, "JsonObject")

    val jsonPrimitive: ClassName = ClassName(JSON, "JsonPrimitive")

    val unionSerializer: ClassName = ClassName(WIRE, "UnionSerializer")

    val neverNull: ClassName = ClassName(WIRE, "NeverNull")

    val serializer: ClassName = ClassName(SERIALIZATION, "KSerializer")

    val deserializationStrategy: ClassName = ClassName(SERIALIZATION, "DeserializationStrategy")

    val serializationException: ClassName = ClassName(SERIALIZATION, "SerializationException")

    val byteString: ClassName = ClassName(BYTES, "ByteString")

    val instant: ClassName = ClassName("kotlin.time", "Instant")

    val jvmInline: ClassName = ClassName("kotlin.jvm", "JvmInline")

    val pattern: ClassName = ClassName("com.davils.kapi.runtime.core.pattern", "Pattern")

    val generated: ClassName = ClassName("com.davils.kore.core.annotation", "DavilsGenerated")

    val criticality: ClassName = ClassName("com.davils.kore.core.concurrency", "Criticality")

    val validatable: ClassName = ClassName("com.davils.kore.core.validation", "Validatable")

    val validationScope: ClassName = ClassName("com.davils.kore.core.validation", "ValidationScope")

    val constraints: ClassName = ClassName(VALIDATION, "Constraints")

    val codes: ClassName = ClassName(VALIDATION, "ConstraintViolationCodes")

    val eachItem: MemberName = MemberName(packageName = VALIDATION, simpleName = "eachItem", isExtension = true)

    val eachEntry: MemberName = MemberName(packageName = VALIDATION, simpleName = "eachEntry", isExtension = true)

    val unknownProperties: MemberName =
        MemberName(packageName = VALIDATION, simpleName = "unknownProperties", isExtension = true)

    val decodeToString: MemberName = MemberName(packageName = BYTES, simpleName = "decodeToString", isExtension = true)

    val patch: ClassName = ClassName(WIRE, "Patch")

    val closedSerializer: ClassName = ClassName(WIRE, "ClosedSerializer")

    val base64: ClassName = ClassName(WIRE, "Base64Serializer")

    val shownText: ClassName = ClassName(WIRE, "ShownText")

    val orderedMap: ClassName = ClassName(WIRE, "OrderedMapSerializer")
}
