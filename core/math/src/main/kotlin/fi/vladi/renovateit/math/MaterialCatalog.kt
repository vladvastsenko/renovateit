package fi.vladi.renovateit.math

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Base64

enum class CatalogKind { TILE, PARQUET, LAMINATE, VINYL, WALLPAPER, PAINT, PRIMER, WATERPROOFING, PANELING }

/** User-declared intended surface, not a manufacturer's slip-resistance or suitability approval. */
enum class TileUse { FLOOR, WALL, BOTH;
    fun allows(floor:Boolean)=this==BOTH||this==(if(floor)FLOOR else WALL)
}

/** Dimensions are millimetres, volume litres, coverage m²/L, price per package.
 * Records are independent from saved calculations. No remote lookup is implied. */
data class CatalogMaterial(
    val id:String, val kind:CatalogKind, val name:String, val brand:String="",val barcode:String="",
    val color:String="",val width:String="",val length:String="",val pack:String="",
    val price:String="0",val volume:String="",val rate:String="",val repeat:String="0",
    val offset:String="0",val photo:String="",val sourceUrl:String="",val wetUnit:String="",val tileUse:TileUse=TileUse.BOTH,val currency:String="EUR",
    val packAreaM2:String="", val thicknessMm:String=""
){
    init {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,80}")))
        require(name.isNotBlank()&&name.length<=120&&brand.length<=100)
        require(barcode.length<=128&&barcode.none{it.isISOControl()})
        require(color.length<=80)
        fun n(v:String,positive:Boolean=false,max:BigDecimal=BigDecimal("1000000")):BigDecimal {
            require(v.length in 1..24 && v.matches(Regex("[0-9]+(\\.[0-9]{1,6})?")))
            return BigDecimal(v).also{require(it>=BigDecimal.ZERO && it<=max && (!positive||it.signum()>0))}
        }
        n(price)
        require(currency in ProjectMarket.currencies)
        if (packAreaM2.isNotEmpty() || thicknessMm.isNotEmpty()) {
            require(kind in setOf(CatalogKind.TILE, CatalogKind.PARQUET, CatalogKind.LAMINATE, CatalogKind.VINYL))
            if (packAreaM2.isNotEmpty()) n(packAreaM2, true)
            if (thicknessMm.isNotEmpty()) n(thicknessMm, true)
        }
        when(kind){
            CatalogKind.TILE,CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL->{
                if(width.isNotBlank())n(width,true)
                if(length.isNotBlank())n(length,true)
                if(pack.isNotBlank())require(pack.toInt() in 1..100000)
            }
            CatalogKind.PANELING->{
                val coverage = n(width,true)
                val stockLength = n(length,true)
                // Match the layout editor's PanelSpec limits. Width means working coverage, not overall width.
                require(coverage in BigDecimal("10")..BigDecimal("1000"))
                require(stockLength in BigDecimal("100")..BigDecimal("20000"))
                require(pack.isEmpty() && price.toBigDecimal().signum()==0)
            }
            CatalogKind.WALLPAPER->{
                if(width.isNotBlank())n(width,true)
                val l=length.takeIf{it.isNotBlank()}?.let{n(it,true)}
                val r=repeat.takeIf{it.isNotBlank()}?.let{n(it)}
                val o=offset.takeIf{it.isNotBlank()}?.let{n(it)}
                if(r!=null&&l!=null)require(r<=l)
                if(o!=null&&r!=null)require(o.signum()==0||o<r)
            }
            CatalogKind.WATERPROOFING->{
                require(wetUnit in setOf("", "KG", "L", "M", "PIECE"))
                if(pack.isNotBlank()){
                    val size=n(pack,true)
                    if(wetUnit=="PIECE")require(size.stripTrailingZeros().scale()<=0)
                }
                if(rate.isNotBlank())n(rate,true,BigDecimal("10000"))
            }
            CatalogKind.PAINT,CatalogKind.PRIMER->{
                if(volume.isNotBlank())n(volume,true,BigDecimal("10000"))
                if(rate.isNotBlank())n(rate,true,BigDecimal("10000"))
                require(color.isEmpty()||color.matches(Regex("#?[0-9a-fA-F]{6}")))
            }
        }
        require(kind==CatalogKind.WATERPROOFING || wetUnit.isEmpty())
        require(kind==CatalogKind.TILE || tileUse==TileUse.BOTH)
        // Stored provenance must remain readable even when a manufacturer changes its routes.
        // Network requests still go through the stricter OfficialProductSource allowlist.
        if(sourceUrl.isNotEmpty()){
            val uri=java.net.URI(sourceUrl)
            require(sourceUrl.length<=2048&&uri.scheme=="https"&&uri.host!=null&&uri.userInfo==null)
        }
        require(photo.length<=48000)
        if(photo.isNotEmpty()){
            val raw=Base64.getDecoder().decode(photo)
            require(raw.size in 4..36000&&raw[0]==0xff.toByte()&&raw[1]==0xd8.toByte())
        }
    }
    val readyForCalculation get()=when(kind){
        CatalogKind.TILE->width.isNotBlank()&&length.isNotBlank()&&pack.isNotBlank()
        CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL->
            width.isNotBlank() && length.isNotBlank() && (pack.isNotBlank() || packAreaM2.isNotBlank())
        CatalogKind.PANELING->true // Both board dimensions are required when saving the card.
        CatalogKind.WALLPAPER->width.isNotBlank()&&length.isNotBlank()&&repeat.isNotBlank()&&offset.isNotBlank()
        CatalogKind.PAINT,CatalogKind.PRIMER->volume.isNotBlank()&&rate.isNotBlank()
        CatalogKind.WATERPROOFING->wetUnit.isNotBlank()&&pack.isNotBlank()
    }
    fun panelDimensionsMicrometres(): Pair<Long, Long> {
        require(kind == CatalogKind.PANELING)
        fun micrometres(mm: String) = BigDecimal(mm).movePointRight(3).setScale(0, RoundingMode.HALF_UP).longValueExact()
        return micrometres(width) to micrometres(length)
    }
    fun packsForArea(requiredM2: BigDecimal, reservePercent: BigDecimal = BigDecimal.ZERO): Long {
        require(requiredM2.signum() > 0 && packAreaM2.isNotEmpty())
        return Procurement.packs(requiredM2, BigDecimal(packAreaM2), reservePercent)
    }
    fun priceIn(targetCurrency:String)=ProjectMarket(currency=targetCurrency).priceFrom(price,currency)
    val displayName get()=listOf(brand,name).filter{it.isNotBlank()}.joinToString(" · ")
}
object CatalogCodec {
    const val MAX=5000
    const val MAX_LENGTH=3_500_000
    private fun e(s:String)=Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun d(s:String)=String(Base64.getUrlDecoder().decode(s),Charsets.UTF_8)
    fun encode(values:List<CatalogMaterial>):String{
        require(values.size<=MAX&&values.map{it.id}.distinct().size==values.size)
        return values.joinToString("\n") { v ->
            val fields = mutableListOf(v.id, v.kind.name, v.name, v.brand, v.barcode, v.color,
                v.width, v.length, v.pack, v.price, v.volume, v.rate, v.repeat, v.offset, v.photo, v.sourceUrl)
            val extended = v.packAreaM2.isNotEmpty() || v.thicknessMm.isNotEmpty()
            val includeCurrency = extended || v.currency != "EUR"
            if (includeCurrency || v.kind == CatalogKind.WATERPROOFING || v.tileUse != TileUse.BOTH) {
                fields += when (v.kind) {
                    CatalogKind.WATERPROOFING -> v.wetUnit
                    CatalogKind.TILE -> v.tileUse.name
                    else -> ""
                }
            }
            if (includeCurrency) fields += v.currency
            if (extended) fields.addAll(listOf(v.packAreaM2, v.thicknessMm))
            fields.joinToString("|", transform = ::e)
        }.also { require(it.length <= MAX_LENGTH) }
    }
    fun decode(raw:String):List<CatalogMaterial>{
        require(raw.length<=MAX_LENGTH)
        if(raw.isEmpty())return emptyList()
        return raw.lines().also{require(it.size<=MAX)}.map{line->
            val a=line.split('|').also{require(it.size in 15..18 || it.size == 20)}.map(::d)
            val kind=CatalogKind.valueOf(a[1]);val extra=a.getOrElse(16){""}
            require(a.size<17||kind in setOf(CatalogKind.TILE,CatalogKind.WATERPROOFING)||a.size>=18&&extra.isEmpty())
            CatalogMaterial(a[0],kind,a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],a[10],a[11],a[12],a[13],a[14],a.getOrElse(15){""},if(kind==CatalogKind.WATERPROOFING)extra else "",if(kind==CatalogKind.TILE&&extra.isNotEmpty())TileUse.valueOf(extra)else TileUse.BOTH,a.getOrElse(17){"EUR"},a.getOrElse(18){""},a.getOrElse(19){""})
        }.also{encode(it)}
    }
    /** Local records win; never overwrite a local product during a restore. */
    fun merge(local:List<CatalogMaterial>,incoming:List<CatalogMaterial>):List<CatalogMaterial>{
        val out=local.toMutableList()
        for(v in incoming)if(out.none{it.id==v.id})out.add(v)
        encode(out)
        return out
    }
}
