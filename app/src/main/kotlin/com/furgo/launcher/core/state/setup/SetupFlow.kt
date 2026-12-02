package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.driving.policy.DrivingPolicy
import com.furgo.launcher.core.driving.policy.PolicyDecision
import com.furgo.launcher.core.driving.policy.SetupAction
import com.furgo.launcher.core.state.features.FeaturePermission
import com.furgo.launcher.core.state.features.FeatureRegistry

/**
 * The first-run steps in the order the user sees them (REQ-CORE-040). The order is a hypothesis for the designer.
 * [needsInteraction] steps are completed only while the driving policy allows setup (REQ-SYS-123); the unit step
 * only shows a result. No step is a safety step: every step is skippable (REQ-CORE-040).
 */
enum class SetupStep(val id: String, val needsInteraction: Boolean) {
    DEFAULT_HOME("default.home", true),
    DEFAULT_APPS("default.apps", true),
    PERMISSIONS("permissions", true),
    UNIT_CHECK("unit.check", false),
    PERFORMANCE("performance.recommend", true),
}

enum class StepOutcome { COMPLETED, SKIPPED }

/** One stored result. Strings, so a stored file with an unknown id or outcome can be read and then rejected. */
data class StepRecord(val stepId: String, val outcome: String)

/** What survives a restart. [records] must list outcomes in step order, without repeats. */
data class SetupProgress(val version: Int = SetupFlow.VERSION, val records: List<StepRecord> = emptyList())

/**
 * Persistence seam. Production must survive process death. [load] returns null when nothing is stored; the flow
 * also treats a throw as "nothing stored". This slice ships no production implementation.
 */
interface SetupStore {
    fun load(): SetupProgress?
    fun save(progress: SetupProgress)
}

sealed interface SetupAdvance {
    /** Recorded. [next] is the step now current, or null when none is pending. */
    data class Recorded(val next: SetupStep?) : SetupAdvance

    /** The driving policy does not allow this step now. Nothing was recorded. */
    data class Blocked(val decision: PolicyDecision) : SetupAdvance

    /** The step is not the current one (stale tap, repeated tap). Nothing was recorded. */
    object NotCurrent : SetupAdvance
}

/** What the screen shows for one step. [outcome] is null while pending. */
data class SetupStepStatus(val step: SetupStep, val outcome: StepOutcome?)

/**
 * First-run setup as a resumable step machine (REQ-CORE-040, 044, 046, 048). The current step is the first one
 * without a stored outcome, so a new instance over the same [store] resumes at the right step. Stored progress
 * is checked on load: an unknown version, step id or outcome, a repeat, a wrong order or too many records
 * restores the start. The start is always safe because no step is required.
 * Progress is saved after every change; a failing store never stops setup, the user may then see a step again.
 *
 * Thread-safe.
 */
class SetupFlow(
    private val store: SetupStore,
    private val driving: DrivingPolicy,
    private val registry: FeatureRegistry,
) {
    private val lock = Any()
    private val outcomes = LinkedHashMap<SetupStep, StepOutcome>()

    init {
        driving.register(ACTION)
        outcomes.putAll(restore())
    }

    /** The step to show, or null when every step has an outcome. */
    fun current(): SetupStep? = synchronized(lock) { currentLocked() }

    fun isFinished(): Boolean = current() == null

    /** Every step with its result, in order. Setup re-entered from settings shows completed steps with their result. */
    fun statuses(): List<SetupStepStatus> = synchronized(lock) {
        SetupStep.entries.map { SetupStepStatus(it, outcomes[it]) }
    }

    /** Whether [step] may be completed now. Steps without interaction are always allowed. */
    fun gate(step: SetupStep): PolicyDecision =
        if (step.needsInteraction) driving.decide(ACTION) else PolicyDecision.Allowed

    /** Permissions the permission step asks about for the features the user enabled (REQ-CORE-041). */
    fun permissionItems(enabledFeatures: Set<String>): List<FeaturePermission> =
        registry.permissionsFor(enabledFeatures)

    /** Records [step] as done. Needs [step] to be current and, for an interactive step, a driving state that allows setup. */
    fun complete(step: SetupStep): SetupAdvance {
        val decision = gate(step)
        return synchronized(lock) {
            when {
                currentLocked() != step -> SetupAdvance.NotCurrent
                !decision.isAllowed -> SetupAdvance.Blocked(decision)
                else -> record(step, StepOutcome.COMPLETED)
            }
        }
    }

    /**
     * Records [step] as skipped. Skipping is allowed in every driving state: it removes a screen instead of
     * adding interaction.
     */
    fun skip(step: SetupStep): SetupAdvance = synchronized(lock) {
        if (currentLocked() != step) SetupAdvance.NotCurrent else record(step, StepOutcome.SKIPPED)
    }

    /** Re-entry from settings: skipped steps become pending again; completed steps keep their result. */
    fun reenter(): SetupStep? = synchronized(lock) {
        if (outcomes.values.removeAll { it == StepOutcome.SKIPPED }) persist()
        currentLocked()
    }

    /** Re-entry for one step the user wants to do again. */
    fun redo(step: SetupStep): SetupStep? = synchronized(lock) {
        if (outcomes.remove(step) != null) persist()
        currentLocked()
    }

    private fun currentLocked(): SetupStep? = SetupStep.entries.firstOrNull { it !in outcomes }

    private fun record(step: SetupStep, outcome: StepOutcome): SetupAdvance {
        outcomes[step] = outcome
        persist()
        return SetupAdvance.Recorded(currentLocked())
    }

    private fun persist() {
        val records = SetupStep.entries.mapNotNull { s -> outcomes[s]?.let { StepRecord(s.id, it.name) } }
        try {
            store.save(SetupProgress(VERSION, records))
        } catch (_: Exception) {
            // Setup goes on in memory; the worst case after a restart is one repeated step.
        }
    }

    private fun restore(): Map<SetupStep, StepOutcome> {
        val stored = try {
            store.load()
        } catch (_: Exception) {
            null
        } ?: return emptyMap()
        if (stored.version != VERSION || stored.records.size > SetupStep.entries.size) return emptyMap()
        val result = LinkedHashMap<SetupStep, StepOutcome>()
        var lastOrdinal = -1
        for (record in stored.records) {
            val step = SetupStep.entries.firstOrNull { it.id == record.stepId } ?: return emptyMap()
            val outcome = StepOutcome.entries.firstOrNull { it.name == record.outcome } ?: return emptyMap()
            if (step.ordinal <= lastOrdinal) return emptyMap()
            lastOrdinal = step.ordinal
            result[step] = outcome
        }
        return result
    }

    companion object {
        const val VERSION = 1

        /** The one driving-policy action every interactive setup step asks for. */
        val ACTION = SetupAction("setup.flow")
    }
}
