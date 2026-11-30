package fi.vladi.renovateit.flooring
import fi.vladi.renovateit.geometry.*
import org.junit.Assert.*
import org.junit.Test
class SkirtingTest {
    @Test fun lengthOnlyUnderestimatesStockWithKerf(){
        val p=RoomPlan.rectangle(2_000_000,1_000_000,2_500_000)
        val r=SkirtingEngine.calculate(p,2_000_000,3000)
        assertEquals(6.0,r.lengthM,1e-8);assertEquals(4,r.stock)
        assertEquals(3,SkirtingEngine.calculate(p,2_000_000,0).stock)
    }
    @Test fun doorUnionAndWallOrder(){
        val p=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000).copy(openings=listOf(
            Opening(0,500_000,1_000_000,0,2_000_000,OpeningKind.DOOR),
            Opening(0,1_000_000,1_000_000,0,2_000_000,OpeningKind.DOOR)))
        val r=SkirtingEngine.calculate(p,2_400_000,3000)
        assertEquals(12.5,r.lengthM,1e-8)
        assertTrue(r.cuts.filter{it.wall==0}.all{it.offset+it.length<=500_000 || it.offset>=2_000_000})
        assertEquals(12_500_000L,r.cuts.sumOf{it.length})
        for(group in r.cuts.groupBy{it.stock}.values){
            for(a in group){assertTrue(a.from+a.length<=2_400_000)
                for(b in group.filter{it.from>a.from})assertTrue(a.from+a.length+3000<=b.from)}
        }
    }
}
