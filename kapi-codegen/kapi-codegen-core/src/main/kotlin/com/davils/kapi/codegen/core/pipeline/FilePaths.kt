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

package com.davils.kapi.codegen.core.pipeline

import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.Keywords
import com.davils.kore.core.validation.violation.ViolationCode

internal object FilePaths {
    fun audit(files: List<GeneratedFile>, findings: Findings, code: ViolationCode) {
        val paths = files.map(GeneratedFile::path).groupBy(String::lowercase)
        val taken = paths.values.filter { same -> same.size > 1 }
        taken.forEach { same ->
            findings.error(
                code,
                "${same.size} generated types become the file ${shown(same.first())}, whose name differs at most in " +
                    "the case of its letters; name one of them with ${Keywords.NAME}",
                location = null,
            )
        }
    }
}
