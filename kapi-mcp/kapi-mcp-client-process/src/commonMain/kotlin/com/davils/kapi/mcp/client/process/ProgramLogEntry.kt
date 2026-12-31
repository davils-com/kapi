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

package com.davils.kapi.mcp.client.process

/**
 * A line a program wrote to its standard error. The program chose the text, so it is no proof of anything and may hold
 * what the program should have kept to itself.
 *
 * @property text the line, with every character escaped that could forge a line of a log or control a terminal, and
 * shortened to [ProcessLineSettings.maxLogLength]. It is escaped already and is not escaped again.
 * @property skipped how many lines were left out right before this one, because the program wrote more than
 * [ProcessLineSettings.maxLogLines] in a second.
 * @since 2.3.0
 */
public class ProgramLogEntry internal constructor(public val text: String, public val skipped: Long) {
    override fun toString(): String = "ProgramLogEntry(${text.length} characters, skipped=$skipped)"
}
