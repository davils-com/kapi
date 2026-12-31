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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.emit.tool.ToolEmitter
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.codegen.core.options.GeneratorOptions

internal class ToolRun(private val options: GeneratorOptions, private val scope: PlanScope) {
    fun files(): List<GeneratedFile> {
        val isOffered = Artifact.Tools in options.artifacts && !scope.findings.hasErrors
        if (!isOffered) return emptyList()
        val tools = ToolPlanner(scope, options.toolSelection).plan()
        val info = scope.document.info
        return listOf(ToolEmitter(options, scope.documentName).emit(info.version, tools))
    }
}
