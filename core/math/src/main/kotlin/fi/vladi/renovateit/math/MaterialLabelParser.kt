package fi.vladi.renovateit.math

import java.math.BigDecimal
import java.text.Normalizer
import java.util.Locale

/** Suggestions from printed label text, not verified product specifications.
 * Only explicit units are accepted. Conflicting values and ranges stay blank. */
data class LabelFacts(
    val brand:String="",val article:String="",val volume:String="",val rate:String="",
    val width:String="",val length:String="",val pack:String="",val repeat:String="",val offset:String="",val wetUnit:String=""
)
object MaterialLabelParser{
    fun normalized(text:String)=Normalizer.normalize(text,Normalizer.Form.NFD)
        .replace(Regex("""\p{M}+"""),"").lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]+""")," ").trim()
    fun containsPhrase(text:String,phrase:String):Boolean{
        val p=normalized(phrase)
        return p.isNotEmpty()&&(" "+normalized(text)+" ").contains(" "+p+" ")
    }
    fun gtin(raw:String):String?{
        val s=raw.trim()
        if(s.length !in setOf(8,12,13,14)||s.any{it !in '0'..'9'})return null
        val sum=s.dropLast(1).reversed().mapIndexed{i,c->(c-'0')*if(i%2==0)3 else 1}.sum()
        if((10-sum%10)%10!=s.last()-'0'||s.all{it=='0'})return null
        return s.padStart(14,'0')
    }
    fun sameCode(a:String,b:String):Boolean{
        if(a.isBlank()||b.isBlank())return false
        return a==b||(gtin(a)!=null&&gtin(a)==gtin(b))
    }
    private const val N="""\d+(?:[.,]\d+)?"""
    private fun number(raw:String,factor:String="1"):String?=runCatching{
        BigDecimal(raw.replace(',','.')).multiply(BigDecimal(factor)).stripTrailingZeros()
            .takeIf{it.signum()>0&&it<=BigDecimal("1000000")&&it.scale()<=6}?.toPlainString()
    }.getOrNull()
    private fun unique(values:List<String?>)=values.filterNotNull().distinct().singleOrNull().orEmpty()
    private fun factor(unit:String)=when(unit.lowercase(Locale.ROOT)){"m","м"->"1000";"cm","см"->"10";else->"1"}
    fun parse(text:String,kind:CatalogKind,brands:List<String> = emptyList()):LabelFacts{
        val brand=brands.distinctBy(::normalized).filter{containsPhrase(text,it)}.singleOrNull().orEmpty()
        val article=Regex("""(?im)(?:^|\s)(?:art(?:icle|ikel|ikla)?\.?(?:\s*(?:no|nr|number)\.?)?|sku|tuotenumero|tuotekoodi|tootekood|артикул)\s*[:#]\s*([A-Z0-9][A-Z0-9._/-]{2,39})\b""")
            .findAll(text).map{it.groupValues[1]}.distinct().toList().singleOrNull().orEmpty()
        if(kind==CatalogKind.PAINT||kind==CatalogKind.PRIMER){
            val volume=unique(Regex("""(?im)(?<![\d.,–-])($N)\s*(l|ml|litres?|liters?|litros?|litri|liter|л|мл)\b(?!\s*/\s*(?:m[²2]|kg)\b)(?!\s*[-–])""")
                .findAll(text).filter{m->
                    val prefix=text.substring(0,m.range.first).takeLast(25)
                    !Regex("""(?i)m[²2]\s*/\s*$""").containsMatchIn(prefix)&&
                    !Regex("""\d\s*[-–]\s*$""").containsMatchIn(prefix)
                }.map{number(it.groupValues[1],if(it.groupValues[2].lowercase(Locale.ROOT) in setOf("ml","мл"))"0.001" else "1")}.toList())
            val rate=if(Regex("""(?i)$N\s*[-–]\s*$N\s*m[²2]\s*/\s*l\b""").containsMatchIn(text))"" else
                unique(Regex("""(?i)(?<![\d.,–-])($N)\s*m[²2]\s*/\s*l\b""").findAll(text).map{number(it.groupValues[1])}.toList())
            return LabelFacts(brand,article,volume,rate)
        }
        if(kind==CatalogKind.WATERPROOFING){
            val rateMatches=Regex("""(?i)(?<![\d.,–-])($N)\s*(kg|l)\s*/\s*m[²2](?![\p{L}\p{N}])""").findAll(text).toList()
            val ranges=Regex("""(?i)$N\s*[-–]\s*$N\s*(?:kg|l)\s*/\s*m[²2](?![\p{L}\p{N}])""").containsMatchIn(text)
            val packs=Regex("""(?i)(?<![\d.,–-])($N)\s*(kg|g|l|ml)\b(?!\s*/)(?!\s*[-–])""").findAll(text).mapNotNull{m->
                if(Regex("""\d\s*[-–]\s*$""").containsMatchIn(text.substring(0,m.range.first).takeLast(20)))return@mapNotNull null
                val u=m.groupValues[2].lowercase(Locale.ROOT)
                number(m.groupValues[1],if(u in setOf("g","ml"))"0.001" else "1")?.let{it to if(u in setOf("kg","g"))"KG" else "L"}
            }.distinct().toList()
            val pack=packs.singleOrNull()
            val rate=if(ranges||pack==null)"" else unique(rateMatches.filter{it.groupValues[2].uppercase(Locale.ROOT)==pack.second}.map{number(it.groupValues[1])})
            return LabelFacts(brand,article,rate=rate,pack=pack?.first.orEmpty(),wetUnit=pack?.second.orEmpty())
        }
        val plank=kind in setOf(CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL)
        val pairs=Regex("""(?i)(?<![\d.,])($N)\s*(mm|cm|m|мм|см|м)?\s*[x×]\s*($N)\s*(mm|cm|m|мм|см|м)?(?:\s*[x×]\s*($N)\s*(mm|cm|m|мм|см|м))?\b(?![²2³3/\d.,]|\s*[x×])""")
            .findAll(text).mapNotNull{m->
                val third=m.groupValues[5].isNotBlank()
                val unit=m.groupValues[6].ifBlank{m.groupValues[4]}
                if(unit.isBlank())return@mapNotNull null
                val a=number(m.groupValues[1],factor(m.groupValues[2].ifBlank{unit}))?:return@mapNotNull null
                val b=number(m.groupValues[3],factor(m.groupValues[4].ifBlank{unit}))?:return@mapNotNull null
                if(third){
                    val c=number(m.groupValues[5],factor(unit))?:return@mapNotNull null
                    // A third dimension is thickness only for a plausible plank profile.
                    val sorted=listOf(a,b,c).sortedBy{it.toBigDecimal()}
                    if(!plank||sorted[0].toBigDecimal()>BigDecimal("50")||sorted[0].toBigDecimal()*BigDecimal("2")>sorted[1].toBigDecimal())return@mapNotNull null
                    sorted[1] to sorted[2]
                }else if(plank&&a.toBigDecimal()>b.toBigDecimal())b to a
                else if(kind==CatalogKind.WALLPAPER&&a.toBigDecimal()>BigDecimal("3000")&&b.toBigDecimal()<BigDecimal("2000"))b to a
                else a to b
            }.distinct().toList().singleOrNull()
        val pack=if(kind==CatalogKind.WALLPAPER)"" else unique(
            Regex("""(?i)(?<![\d.,])(\d+)\s*(?:pcs|pieces|pc|kpl|tk|st|stk|szt|шт|Stück)\.?\s*(?:/|per\s+)(?:pack|box|carton|pkt|pakkaus|pakk|förp|karton|упак|короб)""")
                .findAll(text).map{number(it.groupValues[1])?.takeIf{v->(v.toIntOrNull()?:0) in 1..100000}}.toList())
        fun paperValue(key:String)=unique(Regex("""(?i)(?:$key)\s*[:=]\s*($N)\s*(mm|cm|m|мм|см|м)\b""").findAll(text)
            .map{number(it.groupValues[1],factor(it.groupValues[2]))}.toList())
        return LabelFacts(brand,article,width=pairs?.first.orEmpty(),length=pairs?.second.orEmpty(),pack=pack,
            repeat=if(kind==CatalogKind.WALLPAPER)paperValue("rapport|repeat|raportti|раппорт|raccord|raport|mustri kordus")else "",
            offset=if(kind==CatalogKind.WALLPAPER)paperValue("offset|drop|siirtymä|смещение|versatz|décalage|desplazamiento|przesunięcie|nihke")else "")
    }
}
