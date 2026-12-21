package fi.vladi.renovateit.tiles
import fi.vladi.renovateit.geometry.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
class TileLayoutTest {
    private val m=1_000_000L
    private val s=TileSpec(600_000,600_000,0,3000,100_000,5,BigDecimal.ZERO,BigDecimal("20"))
    private fun rect(w:Long,h:Long)=TileSurface.rectangle(w.toDouble(),h.toDouble())
    @Test fun wholeTileAtFloorAndSymmetricSides(){
        val spec=s.copy(joint=3000)
        val height=2_500_000L
        val r=TileEngine.layout(rect(1_900_000,height),spec,Placement(centered=true,floorAnchor=height))
        fun top(p:TilePiece)=p.shapes.flatMap{it.shell.points}.minOf{it.y}
        fun bottom(p:TilePiece)=p.shapes.flatMap{it.shell.points}.maxOf{it.y}
        val row=r.pieces.filter{kotlin.math.abs(bottom(it)-height)<0.001}.sortedBy{it.shapes.first().shell.points.minOf{p->p.x}}
        assertTrue(row.isNotEmpty())
        assertTrue(row.all{it.height==spec.height})
        assertEquals(row.first().width,row.last().width)
        assertTrue(row.first().width>=spec.width/2)
        assertTrue(r.pieces.filter{top(it)<0.001}.all{it.height<spec.height/2})
        assertEquals(0,r.belowHalf)
        assertTrue(r.narrow>0)
        assertTrue(r.pieces.filter{it.narrow}.all{top(it)<0.001 && it.height<spec.narrow})
        assertEquals(r.placement,TileEngine.compare(rect(1_900_000,height),spec,r.placement).single().placement)
    }
    @Test fun floorStartKeepsAllPatternsAndFullBottomRowWherePossible(){
        val height=2_500_000L
        val spec=s.copy(width=400_000,height=200_000,joint=0)
        val wall=rect(1_900_000,height)
        for(pattern in TilePattern.entries){
            val pos=Placement(pattern,centered=true,floorAnchor=height)
            val result=TileEngine.layout(wall,spec,pos)
            assertEquals(4.75,result.installedM2,1e-8)
            val bottom=result.pieces.filter{piece->piece.shapes.flatMap{it.shell.points}.any{kotlin.math.abs(it.y-height)<0.001}}
            assertTrue(bottom.isNotEmpty())
            if(pattern!=TilePattern.HERRINGBONE)assertTrue(bottom.all{it.height==spec.height})
            val saved=SavedTile(spec,pos,TileSavedCodec.fingerprint(RoomPlan.rectangle(1_900_000,m,height)))
            assertEquals(saved,TileSavedCodec.decode(TileSavedCodec.encode(saved)))
        }
    }
    @Test fun floorDatumSurvivesOpeningsAndBackup(){
        val plan=RoomPlan.rectangle(2*m,3*m,2_500_000).copy(openings=listOf(Opening(0,0,2*m,0,m,OpeningKind.DOOR)))
        val value=SavedTile(s,Placement(centered=true,floorAnchor=plan.wallHeight),TileSavedCodec.fingerprint(plan))
        val decoded=TileSavedCodec.decode(TileSavedCodec.encode(value))
        assertEquals(value,decoded)
        val r=TileEngine.layout(TileSurface.wall(plan,0),s,decoded.placement)
        assertTrue(r.pieces.any{it.height==200_000L})
        assertEquals(0,r.belowHalf)
        assertEquals(1_500_000.0,r.pieces.flatMap{it.shapes}.flatMap{it.shell.points}.maxOf{it.y},0.001)
    }
    @Test fun wallHalfStartsWithWholeTileAndReportsActualThreshold() {
        val spec=s.copy(width=400_000,height=200_000,narrow=50_000)
        val wall=rect(1_040_000,400_000)
        val left=Placement(TilePattern.HALF,centered=true,fromLeft=true)
        val result=TileEngine.layout(wall,spec,left)
        fun row(y:Double)=result.pieces.filter{it.shapes.first().shell.points.minOf{p->p.y}==y}
        assertEquals(listOf(400_000L,400_000L,240_000L),row(200_000.0).map{it.width})
        assertEquals(listOf(200_000L,400_000L,400_000L,40_000L),row(0.0).map{it.width})
        assertEquals(1,result.narrow)
        assertEquals(40_000L,result.pieces.single{it.narrow}.width)
        assertEquals(0,TileEngine.layout(wall,spec.copy(narrow=40_000),left).narrow)
        assertEquals(0,TileEngine.layout(wall,spec.copy(narrow=0),left).narrow)
        val compared=TileEngine.compare(wall,spec,left,wall=true)
        assertEquals(0,compared.first().narrow)
        assertTrue(compared.any{it.placement==left && it.narrow==1})
    }
    @Test fun groutAndOptionalFloorDatumArePreservedInWallStart() {
        val spec=s.copy(width=400_000,height=200_000,joint=3_000,narrow=32_501)
        val height=403_000L
        val wall=rect(1_040_000,height)
        val left=Placement(TilePattern.HALF,centered=true,floorAnchor=height,fromLeft=true)
        val result=TileEngine.layout(wall,spec,left)
        assertEquals(listOf(400_000L,400_000L,234_000L),result.pieces.filter{
            it.shapes.first().shell.points.maxOf{p->p.y}==height.toDouble()
        }.map{it.width})
        assertEquals(32_500L,result.pieces.single{it.narrow}.width)
        assertEquals(0,TileEngine.layout(wall,spec.copy(narrow=32_500),left).narrow)
        assertTrue(TileEngine.compare(wall,spec,left,wall=true).any{!it.placement.fromLeft && it.placement.floorAnchor==height})
        for(placement in listOf(left,left.copy(floorAnchor=null))){
            val saved=SavedTile(spec,placement,TileSavedCodec.fingerprint(RoomPlan.rectangle(1_040_000,m,height)))
            assertEquals(saved,TileSavedCodec.decode(TileSavedCodec.encode(saved)))
        }
    }
    @Test fun rightWallMirrorsHalfRowsWithGroutAndSurvivesSaving() {
        val spec=s.copy(width=400_000,height=200_000,joint=3_000,narrow=50_000)
        val width=1_040_000L
        val height=403_000L
        val wall=rect(width,height)
        val plan=RoomPlan.rectangle(width,m,height)
        for(anchor in listOf(null,height)){
            val right=Placement(TilePattern.HALF,centered=true,floorAnchor=anchor,fromRight=true)
            val left=right.copy(fromRight=false,fromLeft=true)
            val result=TileEngine.layout(wall,spec,right)
            fun ranges(r:LayoutResult, reflected:Boolean)=r.pieces.map { tile->
                val pts=tile.shapes.single().shell.points
                val x0=pts.minOf{it.x}; val x1=pts.maxOf{it.x}
                listOf(pts.minOf{it.y},if(reflected) width-x1 else x0,if(reflected) width-x0 else x1)
            }.toSet()
            assertEquals(ranges(TileEngine.layout(wall,spec,left),true),ranges(result,false))
            val bottom=result.pieces.filter{it.shapes.single().shell.points.maxOf{p->p.y}==height.toDouble()}
            assertEquals(listOf(234_000L,400_000L,400_000L),bottom.map{it.width})
            assertEquals(32_500L,result.pieces.single{it.narrow}.width)
            val saved=SavedTile(spec,right,TileSavedCodec.fingerprint(plan))
            assertEquals(saved,TileSavedCodec.decode(TileSavedCodec.encode(saved)))
            assertTrue(TileEngine.compare(wall,spec,left,wall=true).any{it.placement==right})
        }
    }

    @Test fun floorAnchoredWallAlsoReportsNarrowCeilingCuts() {
        val spec=s.copy(width=400_000,height=200_000,narrow=50_000)
        val height=420_000L
        val result=TileEngine.layout(rect(1_200_000,height),spec,Placement(centered=true,floorAnchor=height))
        assertEquals(3,result.narrow)
        assertTrue(result.pieces.filter{it.narrow}.all{it.height==20_000L})
        assertEquals(0,result.belowHalf) // The existing half-tile hint is lateral in this mode.
    }
    @Test fun exactFit() {
        val r=TileEngine.layout(rect(1_200_000,1_200_000),s,Placement())
        assertEquals(4,r.full);assertEquals(4,r.stock);assertEquals(1L,r.packs);assertEquals(BigDecimal("20"),r.price)
    }
    @Test fun jointIndependentOfKerf() {
        val r=TileEngine.layout(rect(1_203_000,600_000),s.copy(joint=3000),Placement())
        assertEquals(2,r.full);assertEquals(.72,r.installedM2,1e-8)
    }
    @Test fun symmetricEdges() {
        val r=TileEngine.layout(rect(1_000_000,600_000),s,Placement(centered=true))
        val cuts=r.pieces.filter{!it.full}
        assertEquals(2,cuts.size);assertEquals(500_000L,cuts[0].width);assertEquals(cuts[0].width,cuts[1].width);assertEquals(0,r.belowHalf)
    }
    @Test fun centeredExactFitUsesWholeTiles(){
        val r=TileEngine.layout(rect(1_203_000,1_203_000),s.copy(joint=3000),Placement(centered=true))
        assertEquals(4,r.full);assertEquals(0,r.belowHalf)
    }
    @Test fun centeredWithGroutAvoidsSmallCornersOnBothAxes(){
        val r=TileEngine.layout(rect(1_900_000,1_000_000),s.copy(joint=3000),Placement(centered=true))
        assertEquals(0,r.belowHalf)
        assertTrue(r.pieces.all{it.width>=300_000&&it.height>=300_000})
    }
    @Test fun rectangularTilesUseTheirOwnHalfDimensions(){
        val spec=s.copy(width=600_000,height=300_000)
        val r=TileEngine.layout(rect(1_000_000,500_000),spec,Placement(centered=true))
        assertEquals(0,r.belowHalf)
        assertTrue(r.pieces.all{it.width>=300_000&&it.height>=150_000})
    }
    @Test fun unavoidableSmallSurfaceIsReported(){
        val r=TileEngine.layout(rect(200_000,600_000),s,Placement(centered=true))
        assertEquals(1,r.belowHalf);assertEquals(0,r.narrow)
    }
    @Test fun obstacles() {
        val plan=RoomPlan.rectangle(2*m,2*m,2*m).copy(obstacles=listOf(Obstacle(500_000,500_000,m,m)))
        val r=TileEngine.layout(TileSurface.floor(plan),s,Placement())
        assertEquals(3.0,r.installedM2,1e-8);assertTrue(r.reviewPieces>0)
    }
    @Test fun wallOpening() {
        val plan=RoomPlan.rectangle(2*m,2*m,2*m).copy(openings=listOf(Opening(0,0,m,0,m,OpeningKind.DOOR)))
        val r=TileEngine.layout(TileSurface.wall(plan,0),s,Placement())
        assertEquals(3.0,r.installedM2,1e-8)
    }
    @Test fun wallElevationDoorAtBottom() {
        val plan=RoomPlan.rectangle(2*m,2*m,2*m).copy(openings=listOf(Opening(0,0,m,0,m,OpeningKind.DOOR)))
        val surface=TileSurface.wall(plan,0)
        val f=org.locationtech.jts.geom.GeometryFactory()
        assertTrue(surface.covers(f.createPoint(org.locationtech.jts.geom.Coordinate(500_000.0,500_000.0))))
        assertFalse(surface.covers(f.createPoint(org.locationtech.jts.geom.Coordinate(500_000.0,1_500_000.0))))
    }
    @Test fun staggeredPhaseUsesFullPatternPeriod() {
        val surface=rect(2*m,2*m)
        val original=TileEngine.layout(surface,s,Placement(TilePattern.HALF))
        val oneRow=TileEngine.layout(surface,s,Placement(TilePattern.HALF,shiftY=600_000))
        val twoRows=TileEngine.layout(surface,s,Placement(TilePattern.HALF,shiftY=1_200_000))
        assertNotEquals(original.pieces.first().width,oneRow.pieces.first().width)
        assertEquals(original.pieces,twoRows.pieces)
    }
    @Test fun diagonalCovers() {
        val r=TileEngine.layout(rect(2*m,2*m),s,Placement(angle=45.0))
        assertEquals(4.0,r.installedM2,1e-7);assertTrue(r.trimmed>0)
    }
    @Test fun rowPatternsCover() {
        for(p in TilePattern.entries.filter{it!=TilePattern.HERRINGBONE}) assertEquals(2.0,TileEngine.layout(rect(2*m,m),s,Placement(p)).installedM2,1e-7)
    }
    private fun piece(id:Int,w:Long)=TilePiece(id,emptyList(),w,600_000,false,true,false,w*600_000.0/1e12)
    @Test fun kerfPreventsFalseReuse() {
        val p=listOf(piece(1,350_000),piece(2,250_000))
        assertEquals(2,CutPlanner.plan(p,s).maxOf{it.stockId})
        assertEquals(1,CutPlanner.plan(p,s.copy(kerf=0)).maxOf{it.stockId})
    }
    @Test fun reuseAndNoOverlap() {
        val p=listOf(piece(1,350_000),piece(2,247_000))
        val cuts=CutPlanner.plan(p,s)
        assertEquals(1,cuts.maxOf{it.stockId});assertEquals(353_000L,cuts[1].x)
    }
    @Test fun reserveAndCompare() {
        val r=TileEngine.compare(rect(2*m,2*m),s.copy(reserve=BigDecimal("10")),Placement())
        assertTrue(r.size>=4);assertTrue(r.zipWithNext().all { it.first.narrow<=it.second.narrow })
        assertTrue(r.all{it.purchasedTiles>=it.stock*1.1})
    }
    @Test fun herringboneCoversWithoutOverlap() {
        val spec=s.copy(width=600_000,height=200_000)
        val r=TileEngine.layout(rect(2*m,2*m),spec,Placement(TilePattern.HERRINGBONE,45.0))
        assertEquals(4.0,r.installedM2,1e-7)
        val f=org.locationtech.jts.geom.GeometryFactory()
        val polygons=r.pieces.flatMap{it.shapes}.map { shape ->
            fun ring(r:Ring)=f.createLinearRing((r.points+r.points.first()).map{org.locationtech.jts.geom.Coordinate(it.x,it.y)}.toTypedArray())
            f.createPolygon(ring(shape.shell),shape.holes.map(::ring).toTypedArray())
        }
        val union=org.locationtech.jts.operation.union.UnaryUnionOp.union(polygons)
        assertEquals(polygons.sumOf{it.area},union.area,100.0)
    }
    @Test fun nonIntegralRectanglesWithRealGroutAndBothOrientations(){
        val surface=rect(4*m,3*m)
        for(spec in listOf(s.copy(width=600_000,height=200_000,joint=3000),
            s.copy(width=70_000,height=280_000,joint=2000),
            s.copy(width=598_000,height=198_000,joint=3000))){
            for(angle in listOf(0.0,45.0)){
                val r=TileEngine.layout(surface,spec,Placement(TilePattern.HERRINGBONE,angle,centered=true))
                assertTrue(r.installedM2>10.0 && r.installedM2<12.0)
                assertTrue(r.pieces.all{it.width<=spec.width&&it.height<=spec.height})
                val f=org.locationtech.jts.geom.GeometryFactory()
                val polygons=r.pieces.flatMap{it.shapes}.map{shape->
                    fun ring(r:Ring)=f.createLinearRing((r.points+r.points.first()).map{org.locationtech.jts.geom.Coordinate(it.x,it.y)}.toTypedArray())
                    f.createPolygon(ring(shape.shell),shape.holes.map(::ring).toTypedArray())
                }
                val union=org.locationtech.jts.operation.union.UnaryUnionOp.union(polygons)
                assertEquals(polygons.sumOf{it.area},union.area,1000.0)
            }
        }
    }
    @Test(expected=IllegalArgumentException::class) fun incompatibleHerringbone() {
        TileEngine.layout(rect(m,m),s,Placement(TilePattern.HERRINGBONE))
    }
    @Test fun assignedPiecesNeverOverlapAndRespectStock() {
        val rng=java.util.Random(47)
        for(i in 0 until 30) {
            val r=TileEngine.layout(rect(1_000_000L+rng.nextInt(2_000_000),1_000_000L+rng.nextInt(2_000_000)),
                s.copy(joint=3000),Placement(TilePattern.entries[i%3],shiftX=rng.nextInt(603_000).toLong(),shiftY=rng.nextInt(603_000).toLong()))
            assertEquals(r.pieces.size,r.cuts.map{it.pieceId}.distinct().size)
            for(group in r.cuts.groupBy{it.stockId}.values) {
                for(a in group) {
                    assertTrue(a.x>=0 && a.y>=0 && a.x+a.width<=s.width && a.y+a.height<=s.height)
                    for(b in group.filter{it.pieceId>a.pieceId}) {
                        assertTrue(a.x+a.width+s.kerf<=b.x || b.x+b.width+s.kerf<=a.x ||
                            a.y+a.height+s.kerf<=b.y || b.y+b.height+s.kerf<=a.y)
                    }
                }
            }
        }
    }
    @Test fun exactModularHerringboneWithJoint() {
        val spec=s.copy(width=603_000,height=300_000,joint=3000)
        val r=TileEngine.layout(rect(3*m,2*m),spec,Placement(TilePattern.HERRINGBONE))
        assertTrue(r.full>0);assertTrue(r.installedM2<6.0);assertTrue(r.installedM2>5.7)
    }
    @Test fun savedParametersRoundTripAndDetectPlanChange() {
        val plan=RoomPlan.rectangle(2*m,3*m,2*m)
        val value=SavedTile(s,Placement(TilePattern.THIRD,90.0,-100,200,true),TileSavedCodec.fingerprint(plan))
        assertEquals(value,TileSavedCodec.decode(TileSavedCodec.encode(value)))
        assertNotEquals(value.planHash,TileSavedCodec.fingerprint(plan.copy(wallHeight=3*m)))
    }
    @Test(expected=IllegalArgumentException::class) fun limits() {
        TileEngine.layout(rect(100*m,100*m),s.copy(width=1000,height=1000),Placement())
    }
    @Test fun interruptedCutPlannerStops(){
        Thread.currentThread().interrupt()
        try{
            CutPlanner.plan(listOf(piece(1,350_000)),s)
            fail("Interrupted planner continued")
        }catch(_:InterruptedException){}finally{Thread.interrupted()}
    }
    @Test fun groutSelectionAndLegacyRoundTrip(){
        val hash=TileSavedCodec.fingerprint(RoomPlan.rectangle(m,m,m))
        val legacy=SavedTile(s,Placement(),hash)
        assertEquals(legacy,TileSavedCodec.decode(TileSavedCodec.encode(legacy)))
        assertTrue(TileSavedCodec.encode(legacy).startsWith("1|"))
        assertEquals(84,GroutCatalogue.families.sumOf{it.colours.size})
        for(f in GroutCatalogue.families)for(colour in f.colours){
            val choice=GroutCatalogue.choice(f.key,colour)
            val saved=legacy.copy(grout=choice)
            assertEquals(saved,TileSavedCodec.decode(TileSavedCodec.encode(saved)))
            assertEquals(2,GroutCatalogue.labels(choice).size)
        }
    }
    @Test(expected=IllegalArgumentException::class) fun unconfirmedGroutPairRejected(){
        GroutCatalogue.choice("Kiilto","110 Manhattan 2000")
    }
    @Test fun whiteWeberUsesSpecialSiliconeAndReferencesMatchBrand(){
        val white=GroutCatalogue.choice("Weber","11 White")
        assertEquals("weber special silicone",GroutCatalogue.siliconeFor(white))
        assertEquals("weber neutral silicone",GroutCatalogue.siliconeFor(GroutCatalogue.choice("Weber","18 Dark grey")))
        assertEquals(GroutCatalogue.families.map{it.brand}.toSet(),TileMaterials.references.map{it.brand}.toSet())
    }
    @Test fun weberFloorAndWallRemainDistinct(){
        val wall=GroutCatalogue.choice("Weber","18 Dark grey")
        val floor=GroutCatalogue.choice("Weber rapid grout","18 Dark grey")
        assertNotEquals(wall,floor)
        assertEquals("weber rapid grout",GroutCatalogue.family(floor).grout)
        assertEquals("weber classic grout",GroutCatalogue.family(wall).grout)
        assertEquals(floor,GroutCatalogue.decode(GroutCatalogue.encode(floor)))
    }
}
