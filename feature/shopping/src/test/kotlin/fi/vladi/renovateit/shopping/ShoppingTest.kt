package fi.vladi.renovateit.shopping
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
class ShoppingTest {
    private fun b(v:String)=BigDecimal(v)
    private fun demand(id:String,n:String,signature:String="600/600",revision:String="r")=Demand(id,revision,id,Material.TILE,"",Measure.PIECE,b(n),listOf(Pack(b("5"),b("20"))),signature)
    private val source=SourceResult(listOf(demand("a","3"),demand("b","2")),emptyList())
    @Test fun noImplicitMerge(){assertEquals(b("40"),ShoppingEngine.calculate(source,ShoppingState()).total)}
    @Test fun confirmedMergeBeforeRounding(){
        val s=ShoppingState(edits=mapOf("a" to ItemEdit("","sku"),"b" to ItemEdit("","sku")))
        val r=ShoppingEngine.calculate(source,s)
        assertEquals(1,r.rows.size);assertEquals(b("20"),r.total)
    }
    @Test fun incompatibleSkuRemainsSeparate(){
        val s=ShoppingState(edits=mapOf("a" to ItemEdit("","sku"),"b" to ItemEdit("","sku")))
        val r=ShoppingEngine.calculate(SourceResult(listOf(demand("a","3"),demand("b","2","300/300")),emptyList()),s)
        assertEquals(2,r.rows.size);assertEquals(Issue.INCOMPATIBLE,r.warnings.single().issue)
    }
    @Test fun inventoryAndRevisionSafety(){
        val row=ShoppingEngine.calculate(source,ShoppingState()).rows.first()
        val s=ShoppingState(rows=mapOf(row.id to RowEdit(b("3"),true)))
        val r=ShoppingEngine.calculate(source,s).rows.first()
        assertTrue(r.acquired);assertTrue(r.orders.isEmpty())
        val changed=ShoppingEngine.calculate(SourceResult(listOf(demand("a","3",revision="changed")),emptyList()),s).rows.single()
        assertFalse(changed.acquired);assertEquals(b("0"),changed.inventory)
    }
    @Test fun staleExcluded(){
        val p=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000)
        val spec=TileSpec(500_000,500_000,0,0,0,5,b("0"),b("20"))
        val raw=TileSavedCodec.encode(SavedTile(spec,Placement(),TileSavedCodec.fingerprint(p)))
        val c=SavedCalculation("r","Kitchen","tiles",-1,raw)
        val r=DemandEngine.collect(listOf(SourceRoom("r","Kitchen",PlanCodec.encode(p.copy(wallHeight=3_000_000)),listOf(c))))
        assertTrue(r.demands.isEmpty());assertEquals(Issue.STALE,r.warnings.single().issue)
        val fresh=DemandEngine.collect(listOf(SourceRoom("r","Kitchen",PlanCodec.encode(p),listOf(c))))
        assertEquals(0,b("16").compareTo(fresh.demands.single().need))
    }
    @Test fun csvEscapes(){assertEquals("\"'=2+2\";\"a\"\"b\"\r\n",ShoppingCsv.encode(listOf(listOf("=2+2","a\"b"))))}
    @Test fun stateRoundTrip(){
        val s=ShoppingState(mapOf("a" to ItemEdit("Плитка | 1","ABC")),mapOf("id" to RowEdit(b("1.25"),true)),listOf(Extra("x","Кисть",2,b("5.5"),true)))
        assertEquals(s,ShoppingCodec.decode(ShoppingCodec.encode(s)))
    }
}
