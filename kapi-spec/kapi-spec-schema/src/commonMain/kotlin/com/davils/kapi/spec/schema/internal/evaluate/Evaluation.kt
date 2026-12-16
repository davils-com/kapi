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

package com.davils.kapi.spec.schema.internal.evaluate

import com.davils.kapi.spec.schema.RefusalReason
import com.davils.kapi.spec.schema.internal.Refusal
import com.davils.kapi.spec.schema.internal.Trail
import com.davils.kapi.spec.schema.internal.value.Instance

internal typealias Evaluation = DeepRecursiveScope<Step, Evaluated?>

internal suspend fun Evaluation.evaluateKeywords(frame: Frame): Boolean {
    var isValid = true
    for (keyword in frame.node.keywords) {
        val isPassed = with(keyword) { evaluate(frame) }
        isValid = isValid && isPassed
        if (!isValid && frame.sink == null) break
    }
    return isValid
}

internal suspend fun Evaluation.inPlace(
    frame: Frame,
    index: Int,
    keywordTrail: Trail?,
    sink: MutableList<Failure>?,
): Evaluated? {
    val visit = frame.visit
    val inner = Visit(
        instance = visit.instance,
        instanceTrail = visit.instanceTrail,
        keywordTrail = keywordTrail,
        scope = visit.scope,
        chain = visit.chain,
    )
    return callRecursive(Step(index = index, visit = inner, sink = sink))
}

internal suspend fun Evaluation.referenced(frame: Frame, index: Int, keywordTrail: Trail?): Evaluated? {
    val visit = frame.visit
    val chain = visit.chain
    val isCycle = chain?.contains(index) == true
    if (isCycle) {
        throw Refusal(
            RefusalReason.ReferenceCycle,
            "A reference leads back to itself without reading any part of the value",
            visit.instanceTrail,
        )
    }
    val inner = Visit(
        instance = visit.instance,
        instanceTrail = visit.instanceTrail,
        keywordTrail = keywordTrail,
        scope = visit.scope,
        chain = Chain(chain, index),
    )
    return callRecursive(Step(index = index, visit = inner, sink = frame.sink))
}

internal suspend fun Evaluation.descend(
    frame: Frame,
    index: Int,
    child: Instance,
    token: String,
    keywordTrail: Trail?,
    sink: MutableList<Failure>?,
): Boolean {
    val visit = frame.visit
    val inner = Visit(
        instance = child,
        instanceTrail = Trail(visit.instanceTrail, token),
        keywordTrail = keywordTrail,
        scope = visit.scope,
        chain = null,
    )
    return callRecursive(Step(index = index, visit = inner, sink = sink)) != null
}
