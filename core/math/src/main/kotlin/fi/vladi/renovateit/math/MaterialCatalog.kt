package fi.vladi.renovateit.math

import java.math.BigDecimal
import java.util.Base64

enum class CatalogKind { TILE, PARQUET, LAMINATE, VINYL, WALLPAPER, PAINT, PRIMER }

/** Dimensions are millimetres, volume litres, coverage m²/L, price per package.
 * Records are independent from saved calculations. No remote lookup is implied. */
data class CatalogMaterial(
    val id:String, val kind:CatalogKind, val name:String, val brand:String="",val barcode:String="",
    val color:String="",val width:String="",val length:String="",val pack:String="",
    val price:String="0",val volume:String="",val rate:String="",val repeat:String="0",
    val offset:String="0",val photo:String="",val sourceUrl:String=""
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
        when(kind){
            CatalogKind.TILE,CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL->{
                n(width,true);n(length,true);require(pack.toInt() in 1..100000)
            }
            CatalogKind.WALLPAPER->{
                n(width,true);val l=n(length,true);val r=n(repeat);val o=n(offset)
                require(r<=l && (o.signum()==0 || (r.signum()>0&&o<r)))
            }
            CatalogKind.PAINT,CatalogKind.PRIMER->{
                n(volume,true,BigDecimal("10000"));n(rate,true,BigDecimal("10000"))
                require(color.isEmpty()||color.matches(Regex("#?[0-9a-fA-F]{6}")))
            }
        }
        if(sourceUrl.isNotEmpty())require(OfficialProductSource.normalize(sourceUrl,kind).url==sourceUrl)
        require(photo.length<=48000)
        if(photo.isNotEmpty()){
            val raw=Base64.getDecoder().decode(photo)
            require(raw.size in 4..36000&&raw[0]==0xff.toByte()&&raw[1]==0xd8.toByte())
        }
    }
    val displayName get()=listOf(brand,name).filter{it.isNotBlank()}.joinToString(" · ")
}
object CatalogCodec {
    const val MAX=5000
    const val MAX_LENGTH=3_500_000
    private fun e(s:String)=Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun d(s:String)=String(Base64.getUrlDecoder().decode(s),Charsets.UTF_8)
    fun encode(values:List<CatalogMaterial>):String{
        require(values.size<=MAX&&values.map{it.id}.distinct().size==values.size)
        val codes=values.map{it.barcode}.filter{it.isNotBlank()}
        require(codes.distinct().size==codes.size)
        return values.joinToString("\n"){v->listOf(v.id,v.kind.name,v.name,v.brand,v.barcode,v.color,v.width,v.length,v.pack,v.price,v.volume,v.rate,v.repeat,v.offset,v.photo,v.sourceUrl).joinToString("|",transform=::e)}.also{require(it.length<=MAX_LENGTH)}
    }
    fun decode(raw:String):List<CatalogMaterial>{
        require(raw.length<=MAX_LENGTH)
        if(raw.isEmpty())return emptyList()
        return raw.lines().also{require(it.size<=MAX)}.map{line->
            val a=line.split('|').also{require(it.size in 15..16)}.map(::d)
            CatalogMaterial(a[0],CatalogKind.valueOf(a[1]),a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],a[10],a[11],a[12],a[13],a[14],a.getOrElse(15){""})
        }.also{encode(it)}
    }
    /** Local records win; never overwrite a local product during a restore. */
    fun merge(local:List<CatalogMaterial>,incoming:List<CatalogMaterial>):List<CatalogMaterial>{
        val out=local.toMutableList()
        for(v in incoming)if(out.none{it.id==v.id||(v.barcode.isNotBlank()&&it.barcode==v.barcode)})out.add(v)
        encode(out)
        return out
    }
}
