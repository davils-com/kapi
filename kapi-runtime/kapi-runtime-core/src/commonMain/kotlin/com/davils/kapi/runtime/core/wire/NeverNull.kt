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

@file:OptIn(ExperimentalSerializationApi::class)

package com.davils.kapi.runtime.core.wire

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialInfo

/**
 * Marks a property that may be missing but never `null`.
 *
 * A property that may be left out is nullable in Kotlin, although its schema may well refuse `null`. Generated models
 * mark such a property, and every codec that reads through JSON, among them JSON, CBOR and YAML, refuses content that
 * gives it as `null`. A property without the mark reads `null` as if it were missing.
 *
 * @since 2.1.0
 */
@SerialInfo
@Target(AnnotationTarget.PROPERTY)
public annotation class NeverNull
