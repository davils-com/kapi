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

internal class TreeBudget(private val limits: TreeLimits) {
    private var nodes: Int = 0

    var failure: String? = null
        private set

    val isBroken: Boolean get() = failure != null

    fun node() {
        nodes += 1
        if (nodes > limits.maxNodes) fail("The content holds more than ${limits.maxNodes} values")
    }

    fun members(count: Int) {
        if (count > limits.maxMembers) fail("An object of the content has more than ${limits.maxMembers} members")
    }

    fun nesting(depth: Int) {
        if (depth > limits.maxDepth) fail("The content nests deeper than ${limits.maxDepth} levels")
    }

    fun fail(reason: String) {
        failure = failure ?: reason
    }
}
