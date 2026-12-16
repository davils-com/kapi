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

package com.davils.kapi.codegen.core

/**
 * The platforms a generated file compiles for.
 *
 * @since 1.0.0
 */
public enum class GeneratedPlatform {
    /**
     * Every platform of Kotlin Multiplatform that kapi's client runtime supports: the JVM, WebAssembly and
     * Kotlin/Native on `linuxX64`, `macosArm64` and `mingwX64`.
     *
     * @since 1.0.0
     */
    Common,

    /**
     * The JVM and Kotlin/Native, because the file builds on the server runtime on Ktor, which offers no WebAssembly.
     * Such a file uses no API of the JVM.
     *
     * @since 2.0.0
     */
    JvmAndNative,
}
