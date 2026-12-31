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

package com.davils.kapi.codegen.gradle

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.TaskOutcome

private const val COMMON: String = "build/generated/kapi/petstore/common/kotlin/com/example/petstore"

private const val SHARED: String = "build/generated/kapi/petstore/jvmAndNative/kotlin/com/example/petstore"

private const val SERVER: String = "server/"

private const val JVM_COMPILE: String = "compileKotlinJvm"

private const val WASM_COMPILE: String = "compileKotlinWasmJs"

private const val LINUX_COMPILE: String = "compileKotlinLinuxX64"

private const val MACOS_COMPILE: String = "compileKotlinMacosArm64"

private const val WEB_TASKS: Int = 3

private val compiled: List<String> =
    listOf("kapiGeneratePetstore", JVM_COMPILE, WASM_COMPILE, LINUX_COMPILE, MACOS_COMPILE).map { task -> ":$task" }

class MultiplatformBuildTest : FunSpec({
    test("a multiplatform project gets models and a client in commonMain and a server in jvmMain") {
        val consumer = Consumer.create()
        consumer.write(path = "build.gradle", content = fixture("multiplatform.gradle"))
        consumer.write(path = "src/main/openapi/petstore.yaml", content = fixture("petstore.yaml"))

        val result = consumer.build(JVM_COMPILE, WASM_COMPILE)

        compiled.take(WEB_TASKS).forEach { task -> result.outcomeOf(task) shouldBe TaskOutcome.SUCCESS }
        consumer.files(COMMON) shouldContain "model/PetstorePet.kt"
        consumer.files(COMMON) shouldContain "client/PetstorePetsClient.kt"
        consumer.files(COMMON) shouldContain "tool/PetstoreTools.kt"
        consumer.files(COMMON).none { path -> path.startsWith(SERVER) } shouldBe true
        consumer.files(SHARED).any { path -> path.startsWith(SERVER) } shouldBe true
        consumer.files("build/classes/kotlin/jvm/main/com/example/petstore") shouldContain "model/PetstorePet.class"
        consumer.files("build/classes/kotlin/wasmJs/main").shouldNotBeEmpty()
    }

    test("a project with jvmAndNativeMain gets the server there and compiles it for the JVM and Kotlin/Native") {
        val consumer = Consumer.create()
        consumer.write(path = "build.gradle", content = fixture("native.gradle"))
        consumer.write(path = "src/main/openapi/petstore.yaml", content = fixture("petstore.yaml"))

        val result = consumer.build(JVM_COMPILE, WASM_COMPILE, LINUX_COMPILE, MACOS_COMPILE)

        compiled.forEach { task -> result.outcomeOf(task) shouldBe TaskOutcome.SUCCESS }
        consumer.files(COMMON).none { path -> path.startsWith(SERVER) || "Mock" in path } shouldBe true
        consumer.files(SHARED).any { path -> path.startsWith(SERVER) } shouldBe true
        consumer.files(SHARED).any { path -> "Mock" in path } shouldBe true
        consumer.files("build/classes/kotlin/linuxX64/main").shouldNotBeEmpty()
        consumer.files("build/classes/kotlin/macosArm64/main").shouldNotBeEmpty()
    }
})
