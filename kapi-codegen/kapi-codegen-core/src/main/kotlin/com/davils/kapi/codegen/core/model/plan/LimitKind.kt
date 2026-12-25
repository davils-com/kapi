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

package com.davils.kapi.codegen.core.model.plan

internal enum class LimitKind(val keyword: String, val isMinimum: Boolean, val unit: String) {
    MinLength(keyword = "minLength", isMinimum = true, unit = "characters"),
    MaxLength(keyword = "maxLength", isMinimum = false, unit = "characters"),
    MinBytes(keyword = "minLength", isMinimum = true, unit = "bytes"),
    MaxBytes(keyword = "maxLength", isMinimum = false, unit = "bytes"),
    MinItems(keyword = "minItems", isMinimum = true, unit = "items"),
    MaxItems(keyword = "maxItems", isMinimum = false, unit = "items"),
    MinProperties(keyword = "minProperties", isMinimum = true, unit = "entries"),
    MaxProperties(keyword = "maxProperties", isMinimum = false, unit = "entries"),
}
