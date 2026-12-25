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

package com.davils.kapi.runtime.core.path

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val FILE: String = "/files/{name}.{kind}"

private const val ROOT: String = "/users/root"

private const val WILDCARD: String = "/archive/{path...}"

private fun template(text: String): PathTemplate = PathTemplate.parseOrNull(text).shouldNotBeNull()

private infix fun String.against(path: String): List<Pair<String, String>>? = template(this).match(path)

private fun closeness(text: String): Int = template("/$text").segments.single().closeness

class PathTemplateTest : FunSpec({
    context("a template") {
        test("is refused when a brace, a name or a slash is missing or two parameters touch") {
            listOf("pets", "/a/{b", "/a/b}", "/a/{}", "/a/{{b}", "/a/{b}}", "/a/}b{", "/a//b", "/a/{b}{c}")
                .forEach { text -> PathTemplate.parseOrNull(text) shouldBe null }
        }

        test("knows its segments, their parameters and whether it ends with a slash") {
            val file = template("$FILE/")

            file.segments.map(PathSegment::names) shouldBe listOf(emptyList(), listOf("name", "kind"))
            file.hasTrailingSlash shouldBe true
            template(ROOT).hasTrailingSlash shouldBe false
            template("/").segments shouldBe emptyList()
        }

        test("equals one of the same text") {
            template(FILE) shouldBe template(FILE)
            template(FILE).hashCode() shouldBe template(FILE).hashCode()
            template(FILE) shouldNotBe template(ROOT)
            template(FILE).equals(FILE) shouldBe false
            template(FILE).toString() shouldBe "PathTemplate($FILE)"
            template(FILE).segments shouldBe template(FILE).segments
            template(FILE).segments.hashCode() shouldBe template(FILE).segments.hashCode()
            val files = template(FILE).segments.first()
            files.equals("files") shouldBe false
            files.toString() shouldBe "files"
        }

        test("is closer the more of a segment it fixes") {
            closeness("root") shouldBe Int.MAX_VALUE
            closeness("{a}.{b}") shouldBe 1
            closeness("{a}.json") shouldBe ".json".length
            closeness("{a}") shouldBe 0
        }
    }

    context("a path") {
        test("gives every parameter of a segment its value") {
            FILE against "/files/report.tar.gz" shouldBe listOf("name" to "report", "kind" to "tar.gz")
            "/reports/{year}-{month}" against "/reports/2026-12" shouldBe
                listOf("year" to "2026", "month" to "12")
            "/v{n}/{a}--{b}!{c}.json" against "/v2/x-y--z!w.json.json" shouldBe
                listOf("n" to "2", "a" to "x-y", "b" to "z", "c" to "w.json")
        }

        test("does not match without a value for every parameter or without the fixed text") {
            listOf("/files/report", "/files/.pdf", "/files/report.", "/files/.", "/files/", "/files", "/file/a.b")
                .forEach { path -> FILE against path shouldBe null }
            "/a-{x}-a" against "/a-a" shouldBe null
        }

        test("matches no more than one segment whatever the name of the parameter is") {
            WILDCARD against "/archive/2026/12/a.txt" shouldBe null
            WILDCARD against "/archive/2026" shouldBe listOf("path..." to "2026")
        }

        test("matches a fixed segment in every spelling and nothing else") {
            listOf(ROOT, "/users/%72oot", "/%75sers/%72%6f%6F%74").forEach { path ->
                ROOT against path shouldBe emptyList()
            }
            "/a,b/é" against "/a%2cb/%C3%A9" shouldBe emptyList()
            "/a%20b" against "/a%20b" shouldBe emptyList()
            "/%zz" against "/%zz" shouldBe null
            ROOT against "/users/Root" shouldBe null
            ROOT against "/users/%ff" shouldBe null
        }

        test("keeps an encoded reserved character in the raw value and reads an unreserved one as itself") {
            "/users/{id}" against "/users/a%2fb%2Cc,d" shouldBe listOf("id" to "a%2Fb%2Cc,d")
            FILE against "/files/a%2Eb" shouldBe listOf("name" to "a", "kind" to "b")
            "/{a},{b}" against "/x%2Cy,z" shouldBe listOf("a" to "x%2Cy", "b" to "z")
            "/{a},{b}" against "/x%2Cy" shouldBe listOf("a" to "x", "b" to "y")
        }

        test("never splits an escape") {
            "/{a}2{b}" against "/%2Cx2y" shouldBe listOf("a" to "%2Cx", "b" to "y")
            "/{a}C" against "/x%2C" shouldBe null
            "/{a}é" against "/%C3%A9%C3%A9" shouldBe listOf("a" to "%C3%A9")
        }

        test("matches no empty segment in the middle, and a slash at the end only if it has one") {
            val sessions = template("/users/{id}")

            listOf("/users//sessions", "//users/a", "/users/a//", "//").forEach { path ->
                sessions.match(path) shouldBe null
                sessions.matchEnd(path) shouldBe null
            }
            sessions.match("/users/a/") shouldBe null
            "/users/" against "/users/" shouldBe emptyList()
            "/" against "/" shouldBe emptyList()
        }

        test("matches at its end below other routes") {
            val sessions = template("/{id}/sessions")

            sessions.matchEnd("/api/v1/a%2Cb/sessions/") shouldBe listOf("id" to "a%2Cb")
            sessions.matchEnd("/sessions") shouldBe null
            sessions.match("/api/a/sessions") shouldBe null
        }
    }
})
