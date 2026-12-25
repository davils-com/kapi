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

import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.policy.ReadLimits
import com.davils.kapi.spec.core.policy.WorkExhaustedException
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.violation.ViolationCode

private const val INCOMPLETE: String = "incomplete"

/**
 * Collects the changes of one comparison within its limits, each change once.
 *
 * The codes of the changes are `<prefix>.compatibility.<rule>`. Once [ReadLimits.maximumDiagnostics] changes are
 * collected, further changes are counted and reported as one change of the rule `incomplete`; once
 * [ReadLimits.maximumNodes] steps were taken, [step] answers `false` and the comparison is reported as incomplete
 * once. Nothing is dropped silently. A log is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsInternal
public class ChangeLog private constructor(
    private val prefix: String,
    private val settings: ComparisonSettings,
    private val counter: StepCounter,
    private val ledger: Ledger,
    private val sides: Sides,
) {
    /**
     * The limits of the comparison.
     *
     * @since 1.0.0
     */
    public val limits: ReadLimits = settings.limits

    /**
     * Creates an empty log.
     *
     * @param prefix the prefix of the codes, such as `openapi`.
     * @param settings the settings of the comparison.
     * @since 1.0.0
     */
    public constructor(prefix: String, settings: ComparisonSettings) : this(
        prefix = prefix,
        settings = settings,
        counter = StepCounter(settings.limits.maximumNodes),
        ledger = Ledger(settings.limits.maximumDiagnostics),
        sides = Sides(isSwapped = false, outer = null),
    )

    /**
     * Returns a log that records into this one what a client and a provider do in each other's place, such as the
     * request of a webhook, which the provider sends: what breaks clients there breaks providers here.
     *
     * @return the log, which shares the limits and the changes of this one.
     * @since 2.1.0
     */
    public fun reversed(): ChangeLog = ChangeLog(
        prefix = prefix,
        settings = settings,
        counter = counter,
        ledger = ledger,
        sides = Sides(isSwapped = !sides.isSwapped, outer = sides.outer),
    )

    internal fun probe(): ChangeLog = ChangeLog(
        prefix = prefix,
        settings = settings,
        counter = counter,
        ledger = Ledger(settings.limits.maximumDiagnostics),
        sides = Sides(isSwapped = false, outer = this),
    )

    internal fun verdict(direction: Direction): Verdict = Verdict.of(ledger.changes, direction)

    /**
     * Returns the code of [rule].
     *
     * @param rule the rule, such as `path-removed`.
     * @return the code `<prefix>.compatibility.<rule>`.
     * @since 1.0.0
     */
    public fun code(rule: String): ViolationCode = ViolationCode("$prefix.compatibility.$rule")

    /**
     * Records a change of [rule], once.
     *
     * @param rule the rule that found the change.
     * @param impacts what the change means for clients and for providers, in this order.
     * @param message what changed, with every text of a document shown through `SafeText`.
     * @param baseline where the changed part stands in the baseline.
     * @param candidate where the changed part stands in the candidate.
     * @since 1.0.0
     */
    public fun report(
        rule: String,
        impacts: Pair<Impact, Impact>,
        message: String,
        baseline: Location?,
        candidate: Location?,
    ) {
        val [first, second] = impacts
        val change = Change(
            code = code(rule),
            client = second.takeIf { sides.isSwapped } ?: first,
            provider = first.takeIf { sides.isSwapped } ?: second,
            message = message,
            baseline = baseline,
            candidate = candidate,
        )
        ledger.record(change)
    }

    /**
     * Counts one step of the comparison.
     *
     * @param baseline where the comparison stands in the baseline.
     * @param candidate where the comparison stands in the candidate.
     * @return `true` if the comparison may go on, `false` once it took more steps than [ReadLimits.maximumNodes].
     * @since 1.0.0
     */
    public fun step(baseline: Location?, candidate: Location?): Boolean =
        steps(count = 1L, baseline = baseline, candidate = candidate)

    /**
     * Counts [count] steps of the comparison, such as one per value of two enums.
     *
     * @param count the number of steps.
     * @param baseline where the comparison stands in the baseline.
     * @param candidate where the comparison stands in the candidate.
     * @return `true` if the comparison may go on, `false` once it took more steps than [ReadLimits.maximumNodes].
     * @since 1.0.0
     */
    public fun steps(count: Long, baseline: Location?, candidate: Location?): Boolean {
        val isWithin = counter.take(count)
        if (!isWithin) {
            val message = "The comparison stopped after ${limits.maximumNodes} steps, so it may miss changes"
            incomplete(message = message, baseline = baseline, candidate = candidate)
        }
        return isWithin
    }

    /**
     * Counts [count] steps of work outside a schema and ends the comparison once [limits] allow no more, so that
     * nothing is computed whose result nobody would see.
     *
     * @param count the number of steps.
     * @throws WorkExhaustedException if the comparison has no steps left; [compared] ends it and keeps what was found.
     * @since 2.1.0
     */
    public fun spend(count: Long) {
        val isWithin = steps(count = count, baseline = null, candidate = null)
        if (!isWithin) throw WorkExhaustedException("The comparison stopped after ${limits.maximumNodes} steps")
    }

    /**
     * Runs [compare] until it is done or has no steps left, and returns what was reported by then.
     *
     * @param compare reports the changes to this log.
     * @return the comparison, with an `incomplete` change if it stopped early.
     * @since 2.1.0
     */
    public fun compared(compare: () -> Unit): Comparison {
        try {
            compare()
        } catch (_: WorkExhaustedException) {
            return comparison()
        }
        return comparison()
    }

    /**
     * Records that the comparison could not look at a part of the documents, which breaks both sides because nothing
     * is known about it.
     *
     * @param message why the part was left out.
     * @param baseline where the part stands in the baseline.
     * @param candidate where the part stands in the candidate.
     * @since 1.0.0
     */
    public fun incomplete(message: String, baseline: Location?, candidate: Location?) {
        sides.outer?.incomplete(message = message, baseline = baseline, candidate = candidate)
        if (!ledger.isNewGap(message)) return
        report(
            rule = INCOMPLETE,
            impacts = Impact.Breaking to Impact.Breaking,
            message = message,
            baseline = baseline,
            candidate = candidate,
        )
    }

    /**
     * Returns the comparison of every change recorded so far.
     *
     * @return the comparison, with one change of the rule `incomplete` at its end if changes were dropped.
     * @since 1.0.0
     */
    public fun comparison(): Comparison {
        val recorded = ledger.changes
        val dropped = ledger.dropped
        if (dropped == 0) return Comparison(recorded)
        val message = "$dropped further changes were dropped, because a comparison reports at most " +
            "${limits.maximumDiagnostics}"
        val overflow = Change(
            code = code(INCOMPLETE),
            client = Impact.Breaking,
            provider = Impact.Breaking,
            message = message,
        )
        return Comparison(recorded + overflow)
    }

    private data class Sides(val isSwapped: Boolean, val outer: ChangeLog?)
}
