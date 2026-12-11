package fi.vladi.renovateit.math

/** Same two-second returning-launch presentation as MyNest. Monotonic time
 * and a saved deadline avoid restarting the greeting on configuration changes. */
object StartupWelcome {
    const val DURATION_MS=2000L
    fun remaining(deadline:Long,now:Long)=(deadline-now).coerceIn(0L,DURATION_MS)
}
