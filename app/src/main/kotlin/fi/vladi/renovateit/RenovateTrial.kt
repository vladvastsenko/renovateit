package fi.vladi.renovateit

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

internal const val TRIAL_DAY_MS = 86_400_000L
internal const val RENOVATE_TRIAL_DURATION_MS = 7L * TRIAL_DAY_MS
private const val CHECKPOINT_MS = 60_000L

internal data class TrialClock(val wall: Long, val elapsed: Long, val boot: Int)

internal data class RenovateTrialRecord(
    val started: Long, val checkpoint: Long, val elapsed: Long, val boot: Int, val expired: Boolean = false
) {
    fun age(now: TrialClock): Long {
        if (expired || started <= 0L || checkpoint < started || elapsed < 0L || now.wall <= 0L || now.elapsed < 0L)
            return RENOVATE_TRIAL_DURATION_MS
        val sameBoot = boot >= 0 && boot == now.boot && now.elapsed >= elapsed
        if (!sameBoot && now.wall < checkpoint) return RENOVATE_TRIAL_DURATION_MS
        val savedAge = (checkpoint - started).coerceAtMost(RENOVATE_TRIAL_DURATION_MS)
        val wallAge = (now.wall - started).coerceIn(0L, RENOVATE_TRIAL_DURATION_MS)
        val monotonicAge = if (sameBoot)
            (savedAge + (now.elapsed - elapsed).coerceAtMost(RENOVATE_TRIAL_DURATION_MS))
                .coerceAtMost(RENOVATE_TRIAL_DURATION_MS) else savedAge
        return maxOf(savedAge, wallAge, monotonicAge)
    }
}

internal data class RenovateTrialStatus(val started: Boolean = false, val days: Int = 0) {
    val active: Boolean get() = days > 0
}

internal fun renovatePremiumAccess(paid: Boolean, developerPremium: Boolean, trial: RenovateTrialStatus): Boolean =
    paid || developerPremium || trial.active

/** Product-funded, once per installation. This never grants a payment receipt, registers an
 * account, or invokes Billing. Its private preferences are outside ZIPs and Android backups. */
internal class RenovateTrial(
    context: Context,
    private val now: () -> TrialClock = defaultTrialClock(context),
    preferenceName: String = "renovateit_installation_trial"
) {
    private val prefs = context.applicationContext.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private var record = load()

    private fun load(): RenovateTrialRecord? {
        if (prefs.all.isEmpty()) return null
        return runCatching {
            RenovateTrialRecord(prefs.getLong("started", 0), prefs.getLong("checkpoint", 0),
                prefs.getLong("elapsed", -1), prefs.getInt("boot", -1), prefs.getBoolean("expired", false))
        }.getOrElse { RenovateTrialRecord(0, 0, -1, -1, expired = true) }
    }

    private fun persist(value: RenovateTrialRecord): Boolean {
        val ok = prefs.edit().putLong("started", value.started).putLong("checkpoint", value.checkpoint)
            .putLong("elapsed", value.elapsed).putInt("boot", value.boot).putBoolean("expired", value.expired).commit()
        if (ok) record = value
        return ok
    }

    @Synchronized fun start(online: Boolean): Boolean {
        if (!online || record != null) return false
        val time = now()
        if (time.wall <= 0L || time.wall > Long.MAX_VALUE - RENOVATE_TRIAL_DURATION_MS || time.elapsed < 0L) return false
        return persist(RenovateTrialRecord(time.wall, time.wall, time.elapsed, time.boot))
    }

    @Synchronized fun refresh(): RenovateTrialStatus {
        val row = record ?: return RenovateTrialStatus()
        val time = now()
        val age = row.age(time)
        if (age >= RENOVATE_TRIAL_DURATION_MS) {
            if (!row.expired) {
                val retired = row.copy(expired = true)
                if (!persist(retired)) record = retired
            }
            return RenovateTrialStatus(started = true)
        }
        // Persist elapsed progress occasionally, and always after an observed boot transition.
        if (age - (row.checkpoint - row.started) >= CHECKPOINT_MS || row.boot != time.boot) {
            val next = row.copy(checkpoint = row.started + age, elapsed = time.elapsed, boot = time.boot)
            if (!persist(next)) record = next
        }
        val remaining = RENOVATE_TRIAL_DURATION_MS - age
        return RenovateTrialStatus(started = true, days = ((remaining + TRIAL_DAY_MS - 1) / TRIAL_DAY_MS).toInt())
    }
}

private fun defaultTrialClock(context: Context): () -> TrialClock {
    val boot = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
    }.getOrDefault(-1)
    return { TrialClock(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot) }
}
