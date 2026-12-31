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
 * Takes what a program writes to its standard error, where a server of the Model Context Protocol keeps its log.
 *
 * @since 2.3.0
 */
public fun interface ProgramLog {
    /**
     * Takes a line. It is called where the messages of the program are read and holds them back meanwhile, so it
     * returns at once and hands work to somebody else. A failure of it is dropped.
     *
     * @param entry the line.
     * @since 2.3.0
     */
    public fun log(entry: ProgramLogEntry)
}
