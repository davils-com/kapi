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

package com.davils.kapi.codegen.gradle

import com.davils.kapi.codegen.core.launch.LaunchRequest
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.gradle.api.file.DirectoryProperty
import org.gradle.testfixtures.ProjectBuilder
import java.nio.file.Path

private val base: Path = Path.of("work").toAbsolutePath()

internal fun request(): LaunchRequest = LaunchRequest(
    specification = base.resolve("api.yaml"),
    root = base,
    overlays = emptyList(),
    commonKotlin = base,
    jvmAndNativeKotlin = base,
    resources = base,
    report = base.resolve("report.json"),
    sarif = base.resolve("report.sarif"),
    packageName = "com.example",
    apiName = "Api",
    typePrefix = "",
    artifacts = setOf("Models"),
    visibility = "Public",
    generatorVersion = "test",
    acknowledgements = emptyMap(),
)

private fun folder(): DirectoryProperty {
    val project = ProjectBuilder.builder().build()
    return project.objects.directoryProperty()
}

class RequestPlaceTest : FunSpec({
    test("a request gets the folder of the project the build gives") {
        val given = folder().fileValue(base.toFile())
        val place = RequestPlace(isProjectKnown = true)

        place.placed(request(), given).project shouldBe base
        place.placed(request(), folder()).project.shouldBeNull()
    }

    test("a generator from before the folder of a project was known gets the request as it is") {
        val given = folder().fileValue(base.toFile())
        val place = RequestPlace(isProjectKnown = false)

        place.placed(request(), given).project.shouldBeNull()
    }
})
