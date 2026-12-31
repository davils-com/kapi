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

package com.davils.kapi.mcp.server.line

import com.davils.kapi.mcp.server.fixture.ADA
import com.davils.kapi.mcp.server.fixture.USE
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kore.core.principal.principal
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val LINE: Long = 1_024

private fun serverOf(block: LineServerSettingsBuilder.() -> Unit = {}): LineServer =
    lineServer(catalog = catalogOf(), profile = profile, block = block)

private fun refused(block: LineServerSettingsBuilder.() -> Unit) {
    shouldThrow<ValidationException> { serverOf(block) }
}

class LineServerSettingsTest : FunSpec({
    test("a server serves nobody in particular unless told otherwise") {
        val settings = serverOf().settings
        settings.principal shouldBe null
        settings.scopes shouldBe emptySet()
        settings.drainTimeout shouldBe 5.seconds
    }

    test("a server keeps what it was told and shows no scope") {
        val dispatcher = StandardTestDispatcher()
        val server = serverOf {
            principal = principal(ADA)
            scopes = setOf(USE)
            codecs = Codecs.Default
            maxLineBytes = LINE
            drainTimeout = Duration.ZERO
            blocking = dispatcher
            context = dispatcher
        }
        server.settings.principal shouldBe principal(ADA)
        server.settings.scopes shouldBe setOf(USE)
        server.settings.maxLineBytes shouldBe LINE
        server.settings.drainTimeout shouldBe Duration.ZERO
        server.settings.blocking shouldBe dispatcher
        server.settings.context shouldBe dispatcher
        server.toString() shouldNotContain USE
        serverOf().toString() shouldBe
            "LineServer(LineServerSettings(principal=none, maxLineBytes=4194304, drainTimeout=5s))"
    }

    test("a server has bounds, and scopes belong to someone") {
        refused { maxLineBytes = 0 }
        refused { maxLineBytes = Long.MAX_VALUE }
        refused { drainTimeout = (-1).seconds }
        refused { scopes = setOf(USE) }
    }
})
