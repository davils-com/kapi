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

package com.davils.kapi.spec.openapi.write

import com.davils.kapi.spec.openapi.fixture.HARD_DEPTH
import com.davils.kapi.spec.openapi.fixture.callbacksAtHardDepth
import com.davils.kapi.spec.openapi.fixture.depthOf
import com.davils.kapi.spec.openapi.fixture.onWorker
import com.davils.kapi.spec.openapi.fixture.readable
import com.davils.kapi.spec.openapi.fixture.readingAtHardDepth
import com.davils.kapi.spec.openapi.fixture.schemasAtHardDepth
import com.davils.kapi.spec.openapi.fixture.valuesAtHardDepth
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual

class DocumentWriterTest : FunSpec({
    context("a document nested to the hard depth") {
        test("is written with its schemas, values and callbacks within the stack of a worker thread") {
            val texts = schemasAtHardDepth + valuesAtHardDepth + listOf(callbacksAtHardDepth)
            texts.forEach { lines ->
                val document = readingAtHardDepth(lines).readable()

                val written = onWorker { DocumentWriter(document).document(document) }

                depthOf(written) shouldBeGreaterThanOrEqual HARD_DEPTH
            }
        }
    }
})
