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

private const val FREE_FORM_SHARE: Int = 8

internal data class TreeLimits(val maxDepth: Int, val maxNodes: Int, val maxMembers: Int) {
    val maxFreeFormDepth: Int get() = maxDepth - maxDepth / FREE_FORM_SHARE
}
