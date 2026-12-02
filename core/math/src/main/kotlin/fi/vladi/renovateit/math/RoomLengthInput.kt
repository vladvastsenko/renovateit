package fi.vladi.renovateit.math

import java.math.BigDecimal
import java.math.RoundingMode

/** Room dimensions use cm in metric mode; all persisted geometry remains micrometres.
 * Material dimensions and cut sizes deliberately retain their original units. */
object RoomLengthInput {
    fun factor(metric:Boolean):Long=if(metric)10_000L else 25_400L
    fun unit(metric:Boolean):String=if(metric)"cm" else "in"
    fun parse(value:String,metric:Boolean):Long=
        DecimalInput.parse(value).multiply(BigDecimal.valueOf(factor(metric))).setScale(0,RoundingMode.HALF_UP).longValueExact()
    fun format(micrometres:Long,metric:Boolean):String=
        BigDecimal.valueOf(micrometres).divide(BigDecimal.valueOf(factor(metric)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}
