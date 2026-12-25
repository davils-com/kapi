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

import com.davils.kapi.spec.openapi.model.path.PathItem

internal data class Call(
    val context: Context,
    val kind: Kind,
    val name: String,
    val items: Both<Map<String, PathItem>>,
    val depth: Int,
) {
    enum class Kind(val label: String, val removed: String, val added: String) {
        Webhook(label = "webhook", removed = "webhook-removed", added = "webhook-added"),
        Callback(label = "callback", removed = "callback-removed", added = "callback-added"),
    }
}
