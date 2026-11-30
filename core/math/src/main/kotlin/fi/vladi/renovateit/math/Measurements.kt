package fi.vladi.renovateit.math

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

enum class LengthUnit(val micrometres: Long) {
    MM(1000), CM(10000), M(1000000), IN(25400), FT(304800)
}
@JvmInline value class Length(val um: Long) {
    init { require(um >= 0) }
    fun inUnit(unit: LengthUnit, scale: Int = 6): BigDecimal =
        BigDecimal.valueOf(um).divide(BigDecimal.valueOf(unit.micrometres), scale, RoundingMode.HALF_UP)
    companion object {
        // Reject values below storage precision rather than silently rounding.
        fun of(value: BigDecimal, unit: LengthUnit): Length {
            require(value.signum() >= 0)
            return Length(value.multiply(BigDecimal.valueOf(unit.micrometres)).longValueExact())
        }
    }
}
data class Rectangle(val width: Length, val height: Length) {
    init { require(width.um > 0 && height.um > 0) }
    fun areaSquareMetres(): BigDecimal =
        BigDecimal(BigInteger.valueOf(width.um).multiply(BigInteger.valueOf(height.um)), 12)
}
object Procurement {
    fun packs(required: BigDecimal, perPack: BigDecimal, reservePercent: BigDecimal = BigDecimal.ZERO): Long {
        require(required.signum() >= 0 && perPack.signum() > 0 && reservePercent.signum() >= 0)
        val withReserve = required.multiply(BigDecimal.ONE.add(reservePercent.movePointLeft(2)))
        return withReserve.divide(perPack, 0, RoundingMode.CEILING).longValueExact()
    }
    fun cost(packs: Long, pricePerPack: BigDecimal): BigDecimal {
        require(packs >= 0 && pricePerPack.signum() >= 0)
        return pricePerPack.multiply(BigDecimal.valueOf(packs))
    }
    // Return an upper bound at microlitre precision, not a rounded-down estimate.
    fun paintLitres(area: BigDecimal, coats: Int, coverage: BigDecimal, reservePercent: BigDecimal): BigDecimal {
        require(area.signum() >= 0 && coats > 0 && coverage.signum() > 0 && reservePercent.signum() >= 0)
        return area.multiply(BigDecimal.valueOf(coats.toLong()))
            .multiply(BigDecimal.ONE.add(reservePercent.movePointLeft(2)))
            .divide(coverage, 6, RoundingMode.CEILING)
    }
}

/** Bounded plain decimal input for user-entered dimensions and prices. No exponent expansion. */
object DecimalInput {
    private val syntax=Regex("[+-]?(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)")
    fun parse(raw:String):BigDecimal {
        require(raw.length<=64)
        val text=raw.trim()
        require(syntax.matches(text))
        return BigDecimal(text.replace(',','.')).also{require(it.precision()<=32 && it.scale() in 0..12)}
    }
}
