package fi.vladi.renovateit.flooring

import fi.vladi.renovateit.math.DecimalInput

/** Formatting-only changes (including a localized decimal separator) don't detach store packaging. */
fun sameFloorPackageFact(previous:String, next:String):Boolean {
    if(previous == next) return true
    if(previous.isBlank() || next.isBlank()) return previous.isBlank() && next.isBlank()
    return runCatching { DecimalInput.parse(previous).compareTo(DecimalInput.parse(next)) == 0 }.getOrDefault(false)
}
