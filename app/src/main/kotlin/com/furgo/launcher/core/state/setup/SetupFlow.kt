package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.driving.policy.DrivingPolicy
import com.furgo.launcher.core.driving.policy.PolicyDecision
import com.furgo.launcher.core.driving.policy.SetupAction
import com.furgo.launcher.core.state.features.FeaturePermission
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.FeatureSource
import java.util.concurrent.CancellationException

/**
 * The first-run steps in the order the user sees them (REQ-CORE-040). The order is a hypothesis for the designer.
 * No step is a safety step: every step is skippable (REQ-CORE-040).
 */
enum class SetupStep(val id: String) {
    DEFAULT_HOME("default.home"),
    DEFAULT_APPS("default.apps"),
    PERMISSIONS("permissions"),
    UNIT_CHECK("unit.check"),
    PERFORMANCE("performance.recommend"),
}

/**
 * A record that a step was done or skipped, nothing more. Outcomes are not proof: the UI must re-read the live
 * role, permission and unit state before it shows a result. Keep the stored progress out of backups.
 */
enum class StepOutcome { COMPLETED, SKIPPED }

/** One stored result. Strings, so a stored file with an unknown id or outcome can be read and then rejected. */
data class StepRecord(val stepId: String, val outcome: String)

/** What survives a restart. [records] must list outcomes in step order, without repeats. */
data class SetupProgress(val version: Int = SetupFlow.VERSION, val records: List<StepRecord> = emptyList())

/**
 * Persistence seam. Production must survive process death, must bound the bytes it reads before parsing, and must
 * do its I/O off the main thread. [load] returns null when nothing is stored; the flow also treats a throw as
 * "nothing stored". Interruption and cancellation are rethrown, not swallowed. This slice ships no production implementation.
 */
interface SetupStore {
    fun load(): SetupProgress?
    fun save(progress: SetupProgress)
}

/** The step the screen shows and the token that proves a tap belongs to it. Take it from [SetupFlow.ticket]. */
data class SetupTicket(val step: SetupStep, val generation: Long)

sealed interface SetupAdvance {
    /** Recorded. [next] is the step now current, or null when none is pending. */
    data class Recorded(val next: SetupStep?) : SetupAdvance

    /**
     * The driving policy does not allow setup now. Nothing was recorded or saved. The tap spends the ticket: take a new
     * one from [SetupFlow.ticket]. The UI takes the "available when parked" notice from [SetupFlow.mayOpen], not from [NotCurrent].
     */
    data class Blocked(val decision: PolicyDecision) : SetupAdvance

    /**
     * The ticket is stale: another step is current, setup was re-entered or redone, or a previous attempt was
     * [Blocked]. Nothing was recorded. Take a new ticket from [SetupFlow.ticket].
     */
    object NotCurrent : SetupAdvance
}

/** What the screen shows for one step. [outcome] is null while pending. */
data class SetupStepStatus(val step: SetupStep, val outcome: StepOutcome?)

/**
 * One feature that needs permissions, as setup lists it (REQ-CORE-041). Items are never merged across features, so a
 * plugin's permission cannot ride on a launcher feature's reason text. [source] tells the UI whose text it shows.
 */
data class SetupPermissionItem(
    val featureId: String,
    val source: FeatureSource,
    val reason: String,
    val permissions: List<FeaturePermission>,
)

/**
 * First-run setup as a resumable step machine (REQ-CORE-040, 044, 046, 048). The current step is the first one
 * without a stored outcome, so a new instance over the same [store] resumes at the right step. Stored progress
 * is checked on load: an unknown version, step id or outcome, a repeat, a wrong order, too many records or any
 * failure while reading restores the start, except interruption and cancellation, which are rethrown. The start is
 * always safe because no step is required.
 * Progress is saved after every change; a failing store does not stop setup, the user may then see a step again.
 * Interruption and cancellation from the store are rethrown, from [complete], [skip] and [redo] too; the in-memory
 * change (outcome and ticket generation) then stands, unsaved, so [current] already shows the next step.
 *
 * Driving gate: the whole setup surface is one setup action (REQ-CORE-052, REQ-SYS-123). The UI must call
 * [mayOpen] before it shows any step or launches a system prompt. [complete] and [skip] ask again and record
 * nothing when blocked. The REQ-CORE-054 first-run exemption is NOT implemented (owner decision HD-10): on a fresh
 * install with no speed source the state is UNKNOWN, which blocks under the default AS_MOVING policy.
 *
 * The methods are synchronized. They call the store, so callers must stay off the main thread when the store does I/O.
 */
class SetupFlow(
    private val store: SetupStore,
    private val driving: DrivingPolicy,
    private val registry: FeatureRegistry,
) {
    private val lock = Any()
    private val outcomes = LinkedHashMap<SetupStep, StepOutcome>()
    private var generation = 0L

    init {
        check(driving.register(ACTION)) { "setup action could not be registered" }
        outcomes.putAll(restore())
    }

    /** The step to show, or null when every step has an outcome. */
    fun current(): SetupStep? = synchronized(lock) { currentLocked() }

    /** The current step with the token [complete] and [skip] need, or null when none is pending. */
    fun ticket(): SetupTicket? = synchronized(lock) { currentLocked()?.let { SetupTicket(it, generation) } }

    fun isFinished(): Boolean = current() == null

    /** Every step with its result, in order. Setup re-entered from settings shows completed steps with their result. */
    fun statuses(): List<SetupStepStatus> = synchronized(lock) {
        SetupStep.entries.map { SetupStepStatus(it, outcomes[it]) }
    }

    /** Whether the setup surface may open now. Applies to every step, the unit step included. */
    fun mayOpen(): PolicyDecision = driving.decide(ACTION)

    /**
     * What the permission step lists for the features the user enabled (REQ-CORE-041): one item per feature that
     * needs permissions, in registry order, never merged across sources.
     */
    fun permissionItems(enabledFeatures: Set<String>): List<SetupPermissionItem> =
        registry.features
            .filter { it.id in enabledFeatures && it.permissions.isNotEmpty() }
            .map { SetupPermissionItem(it.id, it.source, it.reason, it.permissions) }

    /** Records the ticket's step as done when the ticket is fresh and [mayOpen] allows. */
    fun complete(ticket: SetupTicket): SetupAdvance = advance(ticket, StepOutcome.COMPLETED)

    /** Records the ticket's step as skipped when the ticket is fresh and [mayOpen] allows. */
    fun skip(ticket: SetupTicket): SetupAdvance = advance(ticket, StepOutcome.SKIPPED)

    /**
     * Re-entry from settings. Read-only: nothing is reopened and nothing is saved. Returns every step with its
     * result and invalidates tickets taken before. A step reopens only through [redo].
     */
    fun reenter(): List<SetupStepStatus> = synchronized(lock) {
        generation++
        SetupStep.entries.map { SetupStepStatus(it, outcomes[it]) }
    }

    /**
     * Re-entry for one step the user wants to do again. Returns the step now current. Like [reenter] it records
     * nothing new, but it clears a stored outcome: the caller must gate it with [mayOpen] before it shows the step.
     * When the store rethrows interruption or cancellation, the cleared outcome and the new generation stand, unsaved.
     */
    fun redo(step: SetupStep): SetupStep? = synchronized(lock) {
        generation++
        if (outcomes.remove(step) != null) persist()
        currentLocked()
    }

    private fun advance(ticket: SetupTicket, outcome: StepOutcome): SetupAdvance {
        return synchronized(lock) {
            val decision = mayOpen()
            when {
                ticket.generation != generation || currentLocked() != ticket.step -> SetupAdvance.NotCurrent
                !decision.isAllowed -> {
                    generation++
                    SetupAdvance.Blocked(decision)
                }
                else -> {
                    outcomes[ticket.step] = outcome
                    generation++
                    persist()
                    SetupAdvance.Recorded(currentLocked())
                }
            }
        }
    }

    private fun currentLocked(): SetupStep? = SetupStep.entries.firstOrNull { it !in outcomes }

    private fun persist() {
        val records = SetupStep.entries.mapNotNull { s -> outcomes[s]?.let { StepRecord(s.id, it.name) } }
        try {
            store.save(SetupProgress(VERSION, records))
        } catch (e: VirtualMachineError) {
            throw e
        } catch (e: InterruptedException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Setup goes on in memory; the worst case after a restart is one repeated step.
        }
    }

    private fun restore(): Map<SetupStep, StepOutcome> {
        try {
            val stored = store.load() ?: return emptyMap()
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
        } catch (e: VirtualMachineError) {
            throw e
        } catch (e: InterruptedException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return emptyMap()
        }
    }

    companion object {
        const val VERSION = 1

        /** The one driving-policy action the whole setup surface asks for. */
        val ACTION = SetupAction("setup.flow")
    }
}
