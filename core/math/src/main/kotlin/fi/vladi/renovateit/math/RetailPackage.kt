package fi.vladi.renovateit.math

import java.math.BigDecimal
import java.math.RoundingMode

/** Public package area is often rounded. Infer a board count only when exactly
 * one positive integer reproduces the displayed area at its stated precision. */
object RetailPackage{
    fun count(width:String,length:String,area:String):String{
        val w=width.toBigDecimalOrNull()?:return ""
        val l=length.toBigDecimalOrNull()?:return ""
        val a=area.trim().replace(',','.').toBigDecimalOrNull()?:return ""
        if(w.signum()<=0||l.signum()<=0||a.signum()<=0||a.scale() !in 0..6)return ""
        val piece=w.multiply(l).movePointLeft(6)
        val half=BigDecimal("0.5").movePointLeft(a.scale())
        val lo=a.subtract(half).divide(piece,0,RoundingMode.CEILING).max(BigDecimal.ONE)
        val hi=a.add(half).divide(piece,0,RoundingMode.CEILING).subtract(BigDecimal.ONE)
        return if(lo==hi&&lo<=BigDecimal("100000")&&piece.multiply(lo).setScale(a.scale(),RoundingMode.HALF_UP).compareTo(a)==0)lo.toPlainString() else ""
    }
    /** Compare an explicit quantity with a published area at its displayed precision. */
    fun agrees(width:String,length:String,area:String,quantity:String):Boolean?{
        val w=width.toBigDecimalOrNull()?:return null
        val l=length.toBigDecimalOrNull()?:return null
        val a=area.trim().replace(',','.').toBigDecimalOrNull()?:return null
        val n=quantity.toIntOrNull()?:return null
        if(w.signum()<=0||l.signum()<=0||a.signum()<=0||a.scale() !in 0..6||n !in 1..100000)return null
        return w.multiply(l).multiply(BigDecimal.valueOf(n.toLong())).movePointLeft(6)
            .setScale(a.scale(),RoundingMode.HALF_UP).compareTo(a)==0
    }
    fun validArea(raw:String):String {
        val normalized=raw.replace(',','.')
        val area=normalized.toBigDecimalOrNull() ?: return ""
        return normalized.takeIf { it.length<=24 && area.scale() in 0..6 && area.signum()>0 && area<=BigDecimal("1000000") }.orEmpty()
    }
    fun area(raw:String):String{
        val value=raw.replace('\u00a0',' ')
        val match=Regex("""(?i)^\s*(\d+(?:[.,]\d+)?)\s*(m[²2]|ft[²2]|sq\.?\s*ft\.?|sqft|square feet)\s*(?:(?:/|per\s+)\s*(?:pakkaus|pkt|pack|box|case|paket|karton))?\s*$""").matchEntire(value)?:return ""
        val digits=match.groupValues[1]
        if(match.groupValues[2].startsWith('m',true))return digits
        val feet=digits.replace(',','.').toBigDecimalOrNull()?:return ""
        if(feet.scale()>5||feet.signum()<=0)return ""
        // Square feet converted for the metric constructor at comparable printed precision.
        return feet.multiply(BigDecimal("0.09290304")).setScale(feet.scale()+1,RoundingMode.HALF_UP).toPlainString()
    }
    fun dimension(raw:String):String{
        val value=raw.replace('\u00a0',' ')
        val decimal=Regex("""(?i)^\s*(\d+(?:[.,]\d+)?)\s*(mm|cm|m|in\.?|inch(?:es)?|ft\.?|feet|foot|["″])\s*$""").matchEntire(value)
        val millimeters=if(decimal!=null){
            val factor=when(decimal.groupValues[2].lowercase(java.util.Locale.ROOT).trimEnd('.')){
                "m"->"1000";"cm"->"10";"mm"->"1";"ft","feet","foot"->"304.8";else->"25.4"
            }
            decimal.groupValues[1].replace(',','.').toBigDecimal().multiply(BigDecimal(factor))
        }else{
            val fraction=Regex("""(?i)^\s*(?:(\d{1,5})[- ])?(\d{1,3})/(\d{1,3})\s*(?:in\.?|inch(?:es)?|["″])\s*$""").matchEntire(value)?:return ""
            val numerator=fraction.groupValues[2].toInt()
            val denominator=fraction.groupValues[3].toInt()
            if(numerator<=0||denominator<=numerator)return ""
            val whole=fraction.groupValues[1].toIntOrNull()?:0
            BigDecimal(whole).add(BigDecimal(numerator).divide(BigDecimal(denominator),9,RoundingMode.HALF_UP))
                .multiply(BigDecimal("25.4"))
        }
        if(millimeters.signum()<=0||millimeters>BigDecimal("1000000"))return ""
        return millimeters.setScale(6,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }
    /** The BAUHAUS FI product purchase widget shows Määrä and one-pack area.
     * Only accept when the widget is explicitly at quantity one, or the area
     * is in a per-package label. Never take a recommendation's area. */
    fun bauhausArea(visible:String,quantityOne:Boolean):String{
        if(!quantityOne)return ""
        val lines=visible.lineSequence().map{it.trim()}.filter{it.isNotBlank()}.take(2500).toList()
        val end=lines.indexOfFirst{MaterialLabelParser.normalized(it) in setOf("samankaltaiset tuotteet","muut ostivat myos","suosittelemme","similar products","related products")}
        val main=if(end>=0)lines.take(end)else lines
        return main.indices.filter{MaterialLabelParser.normalized(main[it])=="maara"}.mapNotNull{i->
            main.drop(i+1).take(4).map(::area).firstOrNull{it.isNotBlank()}
        }.distinct().singleOrNull().orEmpty()
    }
}
