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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.core

import com.davils.kapi.mcp.protocol.core.internal.SelectiveLoggerFactory
import com.davils.kapi.mcp.protocol.core.internal.SilentLogger
import com.davils.kapi.mcp.protocol.core.internal.packagelessLoggers
import com.davils.kore.core.annotation.DavilsInternal
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KLoggerFactory
import io.github.oshai.kotlinlogging.KotlinLoggingConfiguration
import io.github.oshai.kotlinlogging.Level
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs

private val other: KLogger = SilentLogger("other")

private val others: KLoggerFactory = object : KLoggerFactory {
    override fun logger(name: String): KLogger = other
}

class SdkLoggingTest : FunSpec({
    test("the SDK writes nothing, everyone else as before") {
        val factory = SelectiveLoggerFactory(others)
        factory.logger("com.example.App") shouldBeSameInstanceAs other
        factory.logger("io.modelcontextprotocolx.App") shouldBeSameInstanceAs other
        val silent = factory.logger("io.modelcontextprotocol.kotlin.sdk.Server").shouldBeInstanceOf<SilentLogger>()
        Level.entries.forEach { level -> silent.isLoggingEnabledFor(level, null) shouldBe false }
        silent.error { error("Nobody asks for it") }
        silent.at(Level.ERROR) { error("Nobody asks for it") }
    }

    test("a logger without a package is silent where the SDK has such ones") {
        val factory = SelectiveLoggerFactory(others)
        val names = listOf("Protocol", "Client", "serializers", "Main")
        val silent = names.filter { name -> factory.logger(name) !== other }
        silent.toSet() shouldBe packagelessLoggers
    }

    test("a logger without a name is silent only where the SDK creates it") {
        SelectiveLoggerFactory(others).logger("") shouldBeSameInstanceAs other
    }

    test("it is silenced once") {
        SdkLogging.silence()
        val factory = KotlinLoggingConfiguration.loggerFactory
        SdkLogging.silence()
        KotlinLoggingConfiguration.loggerFactory shouldBeSameInstanceAs factory
    }
})
