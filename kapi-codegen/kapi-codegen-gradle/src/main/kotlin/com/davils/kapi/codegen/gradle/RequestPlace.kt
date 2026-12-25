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
import org.gradle.api.file.DirectoryProperty

internal class RequestPlace(private val isProjectKnown: Boolean) {
    fun placed(request: LaunchRequest, project: DirectoryProperty): LaunchRequest {
        if (!isProjectKnown || !project.isPresent) return request
        val folder = project.get().asFile
        return request.within(folder.toPath())
    }
}
