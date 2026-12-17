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

package com.davils.kapi.spec.openapi.read.path

import com.davils.kapi.spec.openapi.fixture.CALLBACK_LEVELS
import com.davils.kapi.spec.openapi.fixture.callbacksAtHardDepth
import com.davils.kapi.spec.openapi.fixture.onWorker
import com.davils.kapi.spec.openapi.fixture.readable
import com.davils.kapi.spec.openapi.fixture.readingAtHardDepth
import com.davils.kapi.spec.openapi.model.path.Callback
import com.davils.kapi.spec.openapi.model.path.PathItem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class CallbackReadingTest : FunSpec({
    context("callbacks nested to the hard depth") {
        test("are read within the stack of a worker thread") {
            val reading = onWorker { readingAtHardDepth(callbacksAtHardDepth) }

            val document = reading.readable()
            val elements = document.walk().toList()
            elements.count { element -> element is Callback } shouldBe CALLBACK_LEVELS
            elements.count { element -> element is PathItem } shouldBe CALLBACK_LEVELS + 1
        }
    }
})
