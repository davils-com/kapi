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

import org.gradle.api.file.Directory
import org.gradle.api.file.FileTreeElement
import org.gradle.api.provider.Provider
import org.gradle.api.specs.Spec
import java.io.File

private const val BUILD: String = "build"

private val caches: Set<String> = setOf(".gradle", ".kotlin")

private val scripts: List<String> = listOf("build.gradle.kts", "build.gradle")

internal class BuildOutputs(private val buildDirectory: Provider<Directory>) : Spec<FileTreeElement> {
    override fun isSatisfiedBy(element: FileTreeElement): Boolean {
        val file = element.file
        return file.name in caches || file == buildDirectory.get().asFile || isOfProject(file)
    }

    private fun isOfProject(folder: File): Boolean =
        folder.name == BUILD && scripts.any { script -> folder.resolveSibling(script).isFile }
}
