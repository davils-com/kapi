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

package com.davils.kapi.runtime.core.wire

import com.davils.kore.core.annotation.DavilsInternal

private const val SEPARATORS: String = "/\\"

private const val COLON: Char = ':'

private const val DOT: Char = '.'

private const val PORT_LENGTH: Int = 4

private const val PORTS: String = "0123456789¹²³"

private val relative: Set<String> = setOf("", ".", "..")

private val devices: Set<String> = setOf("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$")

private val ports: Set<String> = setOf("COM", "LPT")

/**
 * Takes a name to store a file under from what a sender wrote.
 *
 * Internal to kapi: every `safeFilename` and the client share it, so they agree on every platform.
 *
 * @since 2.1.0
 */
@DavilsInternal
public object FileNames {
    /**
     * Returns the last segment of [name] after every slash and backslash, without control characters and surrounding
     * blanks.
     *
     * @param name the name or the path a sender wrote.
     * @return the segment, or `null` if nothing usable is left, such as for `..`.
     * @since 2.1.0
     */
    public fun segmentOrNull(name: String): String? {
        val visible = name.filterNot(Char::isISOControl)
        val last = visible.takeLastWhile { char -> char !in SEPARATORS }
        return last.trim().takeIf { segment -> segment !in relative }
    }

    /**
     * Returns the part of [name] a file can be stored under on every platform: its last segment after every colon as
     * well, without dots and blanks at its end, and never a name Windows reserves for a device, such as `CON` or
     * `nul.txt`.
     *
     * @param name the name or the path a sender wrote, which may come from an attacker.
     * @return the safe name, or `null` if nothing usable is left.
     * @since 2.1.0
     */
    public fun safeOrNull(name: String): String? {
        val segment = segmentOrNull(name) ?: return null
        val last = segment.substringAfterLast(COLON).trimStart()
        val safe = last.trimEnd { char -> char == DOT || char.isWhitespace() }
        return safe.takeIf { found -> found.isNotEmpty() && !isDevice(found) }
    }

    private fun isDevice(name: String): Boolean {
        val stem = name.substringBefore(DOT)
        val device = stem.trimEnd().uppercase()
        val isPort = device.length == PORT_LENGTH && device.dropLast(1) in ports && device.last() in PORTS
        return isPort || device in devices
    }
}
