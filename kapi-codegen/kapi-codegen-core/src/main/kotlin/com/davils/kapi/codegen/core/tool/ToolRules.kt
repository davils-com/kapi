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

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.codegen.core.tool.plan.ToolArgument
import com.davils.kapi.codegen.core.tool.plan.ToolHint

private const val MOST_DESCRIPTION: Int = 16_384
private const val READ: String = "GET"
private val portableName: Regex = Regex("[A-Za-z0-9_.-]{1,64}")
private val expression: Regex = Regex("""\{[+/?]?([^{}]*)}""")
private val changing: Set<String> = setOf("PUT", "PATCH", "DELETE")

internal class ToolRules(private val site: ToolSite, private val mark: ToolMark, private val problems: ToolProblems) {
    private val expressions: List<MatchResult> = expression.findAll(mark.uri.orEmpty()).toList()

    val variables: Set<String> = expressions.flatMapTo(mutableSetOf()) { match -> match.groupValues[1].split(',') }

    fun audit(arguments: List<ToolArgument>, hints: Map<ToolHint, Boolean>) {
        names(arguments)
        concealment(arguments)
        effects(hints)
        texts()
        resource(arguments)
        if (site.operation.extensions[Keywords.UPGRADE] != null) refuse("it switches the protocol")
    }

    private fun names(arguments: List<ToolArgument>) {
        val names = arguments.map(ToolArgument::name)
        val counts = names.groupingBy { name -> name }.eachCount()
        counts.filterValues { count -> count > 1 }.keys.forEach { name ->
            refuse("two of its arguments are called ${shown(name)}; name a parameter with ${Keywords.NAME}")
        }
        names.filterNot(portableName::matches).forEach { name ->
            problems.warn(
                CodegenCodes.TOOL_ARGUMENT,
                "Some models refuse the argument ${shown(name)} of the operation ${site.name}, whose name is longer " +
                    "than 64 characters or holds others than letters, digits, _, . and -; name it with " +
                    "${Keywords.NAME}",
                site.operation.location,
            )
        }
    }

    private fun concealment(arguments: List<ToolArgument>) {
        val names = arguments.map(ToolArgument::name).toSet()
        val unknown = mark.fixed.keys + mark.hidden - names
        unknown.forEach { name -> refuse("${Keywords.TOOL} names the argument ${shown(name)}, which it does not take") }
        val required = arguments.filter(ToolArgument::isRequired).map(ToolArgument::name)
        required.filter { name -> name in mark.hidden && name !in mark.fixed }.forEach { name ->
            refuse("${Keywords.TOOL} hides the argument ${shown(name)}, which is required and has no fixed value")
        }
    }

    private fun effects(hints: Map<ToolHint, Boolean>) {
        val isReadOnly = hints[ToolHint.ReadOnly] == true
        if (isReadOnly && hints[ToolHint.Destructive] == true) refuse("its hints say both readOnly and destructive")
        if (isReadOnly && site.method in changing) refuse("its hints say readOnly, but ${site.method} is no read")
    }

    private fun texts() {
        val description = mark.description ?: site.operation.description.orEmpty()
        val title = mark.title.orEmpty()
        if (title.length > ToolTexts.MOST_TITLE) refuse("its title is longer than ${ToolTexts.MOST_TITLE} characters")
        if (description.length > MOST_DESCRIPTION) {
            refuse(
                "its description is longer than $MOST_DESCRIPTION characters; give a shorter one in ${Keywords.TOOL}",
            )
        }
    }

    private fun resource(arguments: List<ToolArgument>) {
        if (mark.isResource != (mark.uri != null)) refuse("a resource needs a uri, and only a resource has one")
        if (!mark.isResource) return
        if (site.method != READ) refuse("a resource is read with $READ, not with ${site.method}")
        val names = arguments.map(ToolArgument::name)
        val unknown = variables - names.toSet()
        unknown.forEach { name -> refuse("its uri names ${shown(name)}, which is no argument") }
        val required = arguments.filter(ToolArgument::isRequired).map(ToolArgument::name)
        val missing = required - variables - mark.fixed.keys
        missing.forEach { name -> refuse("its uri does not name the required argument ${shown(name)}") }
    }

    private fun refuse(message: String) {
        problems.add(message, site.operation.location)
    }
}
