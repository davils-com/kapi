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

package com.davils.kapi.spec.asyncapi.write

import com.davils.kapi.spec.asyncapi.fixture.HARD_DEPTH
import com.davils.kapi.spec.asyncapi.fixture.depthOf
import com.davils.kapi.spec.asyncapi.fixture.onWorker
import com.davils.kapi.spec.asyncapi.fixture.readable
import com.davils.kapi.spec.asyncapi.fixture.readingAtHardDepth
import com.davils.kapi.spec.asyncapi.fixture.schemasAtHardDepth
import com.davils.kapi.spec.asyncapi.fixture.valueAtHardDepth
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class DocumentWriterTest : FunSpec({
    context("a document nested to the hard depth") {
        test("is written with its schemas and values within the stack of a worker thread") {
            (schemasAtHardDepth + listOf(valueAtHardDepth)).forEach { lines ->
                val document = readingAtHardDepth(lines).readable()

                val written = onWorker { DocumentWriter().document(document) }

                depthOf(written) shouldBe HARD_DEPTH
            }
        }
    }
})
