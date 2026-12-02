package fi.vladi.renovateit.shopping
import java.util.Base64
import java.math.BigDecimal
import fi.vladi.renovateit.math.ProjectMarket
object ShoppingCodec{
    private fun e(s:String)=Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun d(s:String)=String(Base64.getUrlDecoder().decode(s),Charsets.UTF_8)
    fun encode(s:ShoppingState):String{
        require(s.edits.size<=2000 && s.rows.size<=2000 && s.extras.size<=1000)
        return (listOf("1")+(if(s.market==ProjectMarket())emptyList()else listOf(listOf("M",s.market.country,s.market.currency).joinToString("|")))+s.edits.toSortedMap().map{(id,v)->listOf("I",e(id),e(v.name),e(v.sku)).joinToString("|")}+
            s.rows.toSortedMap().map{(id,v)->listOf("R",e(id),v.inventory.toPlainString(),v.acquired).joinToString("|")}+
            s.extras.map{v->listOf("E",e(v.id),e(v.name),v.count,v.price.toPlainString(),v.acquired).joinToString("|")}).joinToString("\n").also{require(it.length<=1_000_000)}
    }
    fun decode(raw:String):ShoppingState{
        require(raw.length<=1_000_000)
        val lines=raw.split('\n');require(lines.first()=="1" && lines.size<=5002)
        val items=mutableMapOf<String,ItemEdit>();val rows=mutableMapOf<String,RowEdit>();val extras=mutableListOf<Extra>()
        var market=ProjectMarket();var marketSeen=false
        for(line in lines.drop(1)){
            val a=line.split('|')
            when(a[0]){
                "M"->{require(a.size==3&&!marketSeen);market=ProjectMarket(a[1],a[2]);marketSeen=true}
                "I"->{require(a.size==4);val id=d(a[1]);require(id !in items);items[id]=ItemEdit(d(a[2]),d(a[3]))}
                "R"->{require(a.size==4);val id=d(a[1]);require(id !in rows);rows[id]=RowEdit(BigDecimal(a[2]),a[3].toBooleanStrict())}
                "E"->{require(a.size==6);extras.add(Extra(d(a[1]),d(a[2]),a[3].toLong(),BigDecimal(a[4]),a[5].toBooleanStrict()))}
                else->error("Invalid shopping record")
            }
        }
        require(items.size<=2000 && rows.size<=2000 && extras.size<=1000 && extras.map{it.id}.distinct().size==extras.size)
        return ShoppingState(items,rows,extras,market)
    }
}
