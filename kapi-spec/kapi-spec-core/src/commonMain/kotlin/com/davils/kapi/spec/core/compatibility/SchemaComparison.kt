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

package com.davils.kapi.spec.core.compatibility

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

/**
 * Compares two JSON Schemas, read through [SchemaView]s, and records in a [ChangeLog] what got narrower, wider or
 * different, judged by the [Direction] the data flows in.
 *
 * The comparison follows references one hop at a time, at most `maximumReferenceHops` of the limits of the log in a
 * row, visits every pair of schemas of one direction once, so cyclic schemas end, descends at most `maximumDepth`
 * levels and counts a step of the log per pair and per value of an enum. What it cannot look at within these limits
 * it records as incomplete instead of skipping silently. A comparison is not safe to share between threads.
 *
 * The rules, each recorded as `<prefix>.compatibility.<rule>`: `type-narrowed`, `type-widened`, `type-changed`,
 * `nullable-removed`, `nullable-added`, `accepts`, `opaque`, `max-length`, `min-length`, `maximum`, `minimum`,
 * `max-items`, `min-items`, `max-properties`, `min-properties`, `multiple-of`, `pattern`, `format`, `unique-items`,
 * `enum`, `enum-value-removed`, `enum-value-added`, `const`, `discriminator`, `deprecated`, `property-removed`,
 * `property-added`, `required-property-added`, `property-required`, `property-optional`, `additional-properties`,
 * `items`, `all-of`, `any-of`, `one-of`, `dependent-required` and `incomplete`.
 *
 * A keyword that is missing restricts nothing, so it is compared as the schema that accepts everything. An `allOf` of
 * one schema without further rules is compared as that schema. A schema that becomes an `anyOf` or a `oneOf`, or stops
 * being one, is judged as a whole by the values it accepts. Keywords the comparison does not judge, such as `not`, are
 * reported once they change, breaking both sides.
 *
 * @param log the log the changes go to.
 * @since 1.0.0
 */
@DavilsInternal
public class SchemaComparison(private val log: ChangeLog) {
    private val visited: OrderedSet<ChangeKey> = OrderedSet()

    private val objects: ObjectRules = ObjectRules(chain = ::chainOf)

    private val choices: ChoiceRules = ChoiceRules(resolve = ::resolved)

    private val nesting = DeepRecursiveFunction<Pairing, Unit> { pairing -> nested(pairing) }

    /**
     * Compares [baseline] with [candidate] as schemas of data that flows in [direction].
     *
     * @param baseline the schema of the baseline.
     * @param candidate the schema of the candidate.
     * @param direction the way the data flows.
     * @since 1.0.0
     */
    public fun compare(baseline: SchemaView, candidate: SchemaView, direction: Direction) {
        val scope = PairingScope(log = log, visited = visited)
        val pairing = Pairing(
            baseline = baseline,
            candidate = candidate,
            direction = direction,
            depth = 0,
            scope = scope,
        )
        nesting(pairing)
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.nested(pairing: Pairing) {
        val baseline = resolved(view = pairing.baseline, pairing = pairing)
        val candidate = resolved(view = pairing.candidate, pairing = pairing)
        if (baseline == null || candidate == null) return
        val resolved = pairing.resolved(baseline = baseline, candidate = candidate)
        if (!isWithin(resolved) || !resolved.isFirstVisit()) return
        if (!pairing.isUnwrapped) deprecated(pairing)
        val unwrapped = unwrapped(resolved)
        unwrapped?.let { inner -> callRecursive(inner) } ?: rules(resolved)
    }

    private fun unwrapped(pairing: Pairing): Pairing? {
        val baseline = pairing.baseline
        val candidate = pairing.candidate
        val before = Constraints.onlyMember(baseline).takeIf { candidate.allOf.isEmpty() }
        val after = Constraints.onlyMember(candidate).takeIf { baseline.allOf.isEmpty() }
        if (before == null && after == null) return null
        return pairing.unwrapped(baseline = before ?: baseline, candidate = after ?: candidate)
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.rules(pairing: Pairing) {
        if (choices.isJudged(pairing)) {
            ScalarRules.discriminator(pairing)
            with(choices) { compare(pairing) }
            return
        }
        val before = Constraints.partsOf(view = pairing.baseline, other = pairing.candidate)
        val after = Constraints.partsOf(view = pairing.candidate, other = pairing.baseline)
        if (before != null && after != null) {
            alternatives(pairing = pairing, keyword = Keyword.AllOf, before = before, after = after)
            return
        }
        val isStructured = ScalarRules.compare(pairing)
        if (isStructured) structures(pairing)
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.structures(pairing: Pairing) {
        val baseline = pairing.baseline
        val candidate = pairing.candidate
        with(objects) { compare(pairing) }
        items(pairing)
        alternatives(pairing = pairing, keyword = Keyword.AllOf, before = baseline.allOf, after = candidate.allOf)
        alternatives(pairing = pairing, keyword = Keyword.AnyOf, before = baseline.anyOf, after = candidate.anyOf)
        alternatives(pairing = pairing, keyword = Keyword.OneOf, before = baseline.oneOf, after = candidate.oneOf)
        with(UnjudgedRules) { compare(pairing) }
        with(SubtypeRules) { compare(pairing) }
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.items(pairing: Pairing) {
        val before = pairing.baseline.items
        val after = pairing.candidate.items
        if (before != null && after != null) callRecursive(pairing.child(baseline = before, candidate = after))
        if (before == null && after?.let(::isAnything) == false) {
            val message = "The items of an array ${pairing.label} are now described by a schema"
            pairing.report(rule = "items", impacts = pairing.narrowed, message = message)
        }
        if (after == null && before?.let(::isAnything) == false) {
            val message = "The items of an array ${pairing.label} are no longer described by a schema"
            pairing.report(rule = "items", impacts = pairing.widened, message = message)
        }
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.alternatives(
        pairing: Pairing,
        keyword: Keyword,
        before: List<SchemaView>,
        after: List<SchemaView>,
    ) {
        if (before.size != after.size) {
            val isMoreNarrower = keyword.isNarrowedByMore || before.isEmpty() || after.isEmpty()
            val isNarrowed = after.size > before.size == isMoreNarrower
            val impacts = pairing.narrowed.takeIf { isNarrowed } ?: pairing.widened
            val counts = "from ${before.size} to ${after.size} schemas"
            val message = "The ${keyword.text} of a schema ${pairing.label} changes $counts"
            pairing.report(rule = keyword.rule, impacts = impacts, message = message)
        }
        val pairs = before.zip(after)
        pairs.forEach { [old, new] -> callRecursive(pairing.child(baseline = old, candidate = new)) }
    }

    private fun deprecated(pairing: Pairing) {
        val isDeprecatedBefore = chainOf(pairing.baseline).any(SchemaView::isDeprecated)
        val isDeprecatedAfter = chainOf(pairing.candidate).any(SchemaView::isDeprecated)
        val message = "A schema ${pairing.label} is deprecated"
        if (isDeprecatedAfter && !isDeprecatedBefore) {
            pairing.report(rule = "deprecated", impacts = Impact.Info to Impact.Info, message = message)
        }
    }

    private fun resolved(view: SchemaView, pairing: Pairing): SchemaView? {
        val limit = log.limits.maximumReferenceHops
        val chain = generateSequence(view, SchemaView::target).take(limit + 1)
        val last = chain.last()
        val isTooLong = last.target != null
        val isUnresolved = last.isUnresolved
        if (isTooLong) pairing.incomplete("A schema ${pairing.label} passes through more than $limit references")
        if (isUnresolved) pairing.incomplete("A reference of a schema ${pairing.label} leads nowhere")
        return last.takeIf { !isTooLong && !isUnresolved }
    }

    private fun hopsOf(view: SchemaView): List<Hop> {
        val limits = log.limits
        val first = Hop(view = view, references = 0, members = 0)
        val hops = generateSequence(first) { hop -> hop.takeIf { found -> found.isWithin(limits) }?.next() }
        return hops.toList()
    }

    private fun chainOf(view: SchemaView): List<SchemaView> = hopsOf(view).map(Hop::view)

    private fun isAnything(view: SchemaView): Boolean = Constraints.isAnything(chainOf(view).last())

    private fun isWithin(pairing: Pairing): Boolean {
        val limit = log.limits.maximumDepth
        val isShallow = pairing.depth <= limit
        if (!isShallow) pairing.incomplete("A schema ${pairing.label} is nested deeper than $limit levels")
        return isShallow && log.step(baseline = pairing.baseline.location, candidate = pairing.candidate.location)
    }

    private enum class Keyword(val rule: String, val text: String, val isNarrowedByMore: Boolean) {
        AllOf(rule = "all-of", text = "allOf", isNarrowedByMore = true),
        AnyOf(rule = "any-of", text = "anyOf", isNarrowedByMore = false),
        OneOf(rule = "one-of", text = "oneOf", isNarrowedByMore = false),
    }
}
