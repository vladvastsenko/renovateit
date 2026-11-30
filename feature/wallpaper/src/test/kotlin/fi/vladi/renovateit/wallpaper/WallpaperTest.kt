package fi.vladi.renovateit.wallpaper
import fi.vladi.renovateit.geometry.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
class WallpaperTest {
    private val m=1_000_000L
    private val s=PaperSpec(500_000,10*m,0,0,Match.FREE,false,50_000,50_000,0,0,0,
        BigDecimal.ZERO,BigDecimal("20"),BigDecimal("200"),BigDecimal("1"),BigDecimal("5"))
    private val p=RoomPlan.rectangle(2*m,m,2_500_000)
    @Test fun restoreSingleWallDoesNotSelectOtherWallsOrReuseTheirStock(){
        val hash=PaperSavedCodec.fingerprint(p)
        val old=SavedPaper(s.copy(existing=listOf(ExistingRoll(5*m,0))),listOf(0,1,2),hash)
        val restored=requireNotNull(PaperSavedCodec.forSurfaces(listOf(old),listOf(1)))
        assertEquals(listOf(1),restored.walls);assertTrue(restored.spec.existing.isEmpty())
        assertNull(PaperSavedCodec.forSurfaces(listOf(old),listOf(3)))
        val groups=PaperSavedCodec.assign(listOf(old),restored.copy(spec=restored.spec.copy(width=530_000)))
        assertEquals(listOf(0,2),groups.first().walls);assertEquals(old.spec,groups.first().spec)
        assertEquals(listOf(1),groups.last().walls)
        assertEquals(1,groups.sumOf{it.spec.existing.size})
    }
    @Test fun restoreMixedGroupDoesNotSilentlyShrinkSelection(){
        val hash=PaperSavedCodec.fingerprint(p)
        val a=SavedPaper(s,listOf(0,2),hash)
        val b=SavedPaper(s.copy(width=530_000),listOf(1,3),hash)
        assertNull(PaperSavedCodec.forSurfaces(listOf(a,b),listOf(0,1)))
        assertEquals(a,PaperSavedCodec.forSurfaces(listOf(a,b),listOf(2,0)))
        assertNull(PaperSavedCodec.forSurfaces(listOf(a),listOf(0,1)))
    }
    @Test fun independentWallpaperAssignments(){
        val hash=PaperSavedCodec.fingerprint(p)
        val old=SavedPaper(s,listOf(0,1,2,3),hash)
        val next=SavedPaper(s.copy(width=530_000,rollPrice=BigDecimal("35")),listOf(1,3),hash)
        val groups=PaperSavedCodec.assign(listOf(old),next)
        assertEquals(listOf(0,2),groups[0].walls)
        assertEquals(listOf(1,3),groups[1].walls)
        assertEquals(next,groups[1])
        assertEquals(groups,PaperSavedCodec.decodeAll(PaperSavedCodec.encodeAll(groups)))
        assertEquals(listOf(old),PaperSavedCodec.decodeAll(PaperSavedCodec.encode(old)))
        assertEquals(listOf(next.copy(walls=listOf(0,1,2,3))),PaperSavedCodec.assign(groups,next.copy(walls=listOf(0,1,2,3))))
    }
    @Test(expected=IllegalArgumentException::class) fun overlappingWallpaperGroupsRejected(){
        val v=SavedPaper(s,listOf(0,1),PaperSavedCodec.fingerprint(p))
        PaperSavedCodec.encodeAll(listOf(v,v.copy(walls=listOf(1,2))))
    }
    @Test fun freeMatch() {
        val r=WallpaperEngine.calculate(p,s,listOf(0))
        assertEquals(4,r.pieces.size);assertEquals(2,r.rolls.size);assertEquals(5.0,r.netM2,1e-9)
        assertTrue(r.pieces.all{it.cutLength==2_600_000L});assertEquals(1L,r.gluePacks)
    }
    @Test fun straightMatchActualPhase() {
        val r=WallpaperEngine.calculate(p,s.copy(match=Match.STRAIGHT,repeat=640_000,firstPhase=100_000),listOf(0))
        assertTrue(r.pieces.all{it.phase==50_000L})
        assertTrue(r.rolls.flatMap{it.cuts}.all{it.start%640_000==50_000L})
    }
    @Test fun halfDropPhases() {
        val r=WallpaperEngine.calculate(p,s.copy(match=Match.OFFSET,repeat=640_000,offset=320_000),listOf(0))
        assertEquals(listOf(590_000L,270_000L,590_000L,270_000L),r.pieces.map{it.phase})
    }
    @Test fun windowSplitsOnlyFullyBlockedBand() {
        val plan=p.copy(openings=listOf(Opening(0,500_000,500_000,800_000,1*m,OpeningKind.WINDOW)))
        val r=WallpaperEngine.calculate(plan,s,listOf(0))
        val parts=r.pieces.filter{it.strip==2}
        assertEquals(2,parts.size);assertEquals(listOf(0L,1_700_000L),parts.map{it.top})
        assertEquals(4.5,r.netM2,1e-9)
        assertEquals(listOf(800_000L,900_000L),parts.map{it.cutLength})
    }
    @Test fun partialOpeningKeepsFullStrip() {
        val plan=p.copy(openings=listOf(Opening(0,100_000,300_000,0,2*m,OpeningKind.DOOR)))
        val r=WallpaperEngine.calculate(plan,s,listOf(0))
        assertEquals(4,r.pieces.size);assertEquals(2_600_000L,r.pieces.first().cutLength)
    }
    @Test fun lowerWindowPiecePhaseIncludesHeight() {
        val plan=p.copy(openings=listOf(Opening(0,500_000,500_000,800_000,1*m,OpeningKind.WINDOW)))
        val r=WallpaperEngine.calculate(plan,s.copy(match=Match.STRAIGHT,repeat=640_000),listOf(0))
        assertEquals(Math.floorMod(1_700_000L-50_000,640_000L),r.pieces.filter{it.strip==2}.last().phase)
    }
    @Test fun reverseFreeAlternates() {
        val r=WallpaperEngine.calculate(p,s.copy(reverse=true),listOf(0))
        assertEquals(listOf(false,true,false,true),r.pieces.map{it.reversed})
    }
    @Test(expected=IllegalArgumentException::class) fun rejectReversePattern(){s.copy(match=Match.STRAIGHT,repeat=640_000,reverse=true)}
    @Test(expected=IllegalArgumentException::class) fun impossiblePhase(){WallpaperEngine.calculate(p,s.copy(rollLength=2_600_000,repeat=640_000,match=Match.STRAIGHT),listOf(0))}
    @Test fun rollConservationAndPhase() {
        val spec=s.copy(match=Match.OFFSET,repeat=640_000,offset=320_000,rollPhase=123_000)
        val plan=p.copy(openings=listOf(Opening(0,500_000,500_000,800_000,m,OpeningKind.WINDOW)))
        val r=WallpaperEngine.calculate(plan,spec)
        assertEquals(r.pieces.size,r.rolls.flatMap{it.cuts}.map{it.piece}.distinct().size)
        for(roll in r.rolls) {
            var end=0L
            for(c in roll.cuts) {
                assertEquals(end+c.skipped,c.start);assertEquals(Math.floorMod(spec.rollPhase+c.start,spec.repeat),c.phase)
                assertEquals(r.pieces[c.piece-1].cutLength,c.end-c.start);end=c.end
            }
            assertEquals(spec.rollLength,end+roll.remaining)
        }
    }
    @Test fun reserveAndCost() {
        val r=WallpaperEngine.calculate(p,s.copy(reserve=BigDecimal("10")),listOf(0))
        assertEquals(3L,r.purchasedRolls);assertEquals(2L,r.gluePacks);assertEquals(BigDecimal("70"),r.total)
    }
    @Test fun comparePreservesArea() {
        val r=WallpaperEngine.compare(p,s,listOf(0))
        assertTrue(r.size>=4);assertTrue(r.all{absDiff(it.netM2,5.0)<1e-9})
        assertTrue(r.zipWithNext().all{it.first.purchasedRolls<=it.second.purchasedRolls})
    }
    private fun absDiff(a:Double,b:Double)=kotlin.math.abs(a-b)
    @Test fun saveRestoreAndGeometryChange() {
        val v=SavedPaper(s.copy(match=Match.OFFSET,repeat=640_000,offset=320_000),listOf(0,2),PaperSavedCodec.fingerprint(p))
        assertEquals(v,PaperSavedCodec.decode(PaperSavedCodec.encode(v)))
        assertNotEquals(v.hash,PaperSavedCodec.fingerprint(p.copy(wallHeight=3*m)))
    }
    @Test fun shortRemainderCanBeReusedWithMatchingPhase() {
        val spec=s.copy(rollLength=3_000_000,match=Match.STRAIGHT,repeat=500_000,topTrim=0,bottomTrim=0)
        fun piece(id:Int,length:Long,phase:Long)=PaperPiece(id,0,id,0,length,length,phase,false,emptyList(),0.0)
        val r=RollPlanner.plan(listOf(piece(1,2_100_000,0),piece(2,500_000,250_000)),spec)
        assertEquals(1,r.size)
        assertEquals(2_250_000L,r.single().cuts[1].start)
        assertEquals(250_000L,r.single().remaining)
    }
    @Test fun existingRollPhaseAndPurchase() {
        val spec=s.copy(match=Match.STRAIGHT,repeat=640_000,existing=listOf(ExistingRoll(2_600_000,590_000),ExistingRoll(2_600_000,0)))
        val r=WallpaperEngine.calculate(RoomPlan.rectangle(500_000,m,2_500_000),spec,listOf(0))
        assertEquals(1,r.existingUsed);assertEquals(0L,r.purchasedRolls)
        assertEquals(0L,r.rolls.single().cuts.single().start)
        assertEquals(1,r.rolls.single().id)
        assertEquals(1L,r.gluePacks);assertEquals(BigDecimal("5"),r.total)
    }
    @Test fun incompatibleExistingRollNotUsed() {
        val spec=s.copy(match=Match.STRAIGHT,repeat=640_000,existing=listOf(ExistingRoll(2_600_000,0)))
        val r=WallpaperEngine.calculate(RoomPlan.rectangle(500_000,m,2_500_000),spec,listOf(0))
        assertEquals(0,r.existingUsed);assertEquals(1L,r.purchasedRolls)
        assertEquals(2,r.rolls.single().id)
    }
    @Test fun existingStockCodec() {
        val v=SavedPaper(s.copy(existing=listOf(ExistingRoll(m,0))),listOf(0),PaperSavedCodec.fingerprint(p))
        assertEquals(v,PaperSavedCodec.decode(PaperSavedCodec.encode(v)))
    }
    @Test fun edgeStripWidthAndReverseOrientation() {
        val plan=RoomPlan.rectangle(750_000,m,2_500_000)
        val r=WallpaperEngine.calculate(plan,s.copy(reverse=true),listOf(0))
        assertEquals(2,r.pieces.size)
        assertEquals(500_000L,r.pieces[0].visibleWidth)
        assertEquals(250_000L,r.pieces[1].visibleWidth)
        assertEquals(250_000L,r.pieces[1].sourceAcross)
        assertTrue(r.pieces[1].reversed)
        val normal=WallpaperEngine.calculate(plan,s,listOf(0))
        assertEquals(0L,normal.pieces[1].sourceAcross)
    }
    @Test fun randomizedLayoutsConserveAreaLengthAndPhase() {
        val random=java.util.Random(51)
        for(i in 0 until 24) {
            val width=1_000_000L+random.nextInt(2_000_000)
            val plan=RoomPlan.rectangle(width,m,2_500_000).copy(openings=listOf(
                Opening(0,100_000,600_000,500_000,900_000,OpeningKind.WINDOW)))
            val spec=s.copy(match=Match.OFFSET,repeat=640_000,offset=320_000,rollPhase=random.nextInt(640_000).toLong(),
                horizontalShift=random.nextInt(500_000).toLong(),existing=listOf(ExistingRoll(2_000_000,random.nextInt(640_000).toLong())))
            val result=WallpaperEngine.calculate(plan,spec,listOf(0))
            assertEquals(width*2_500_000.0/1e12-0.54,result.netM2,1e-8)
            assertEquals(result.netM2,result.pieces.sumOf{it.areaM2},1e-8)
            assertEquals(result.pieces.size,result.rolls.flatMap{it.cuts}.map{it.piece}.distinct().size)
            for(roll in result.rolls) {
                var end=0L
                for(c in roll.cuts) {
                    assertTrue(c.start>=end && c.end<=roll.capacity)
                    assertEquals(Math.floorMod(roll.startPhase+c.start,spec.period),c.phase)
                    val piece=result.pieces[c.piece-1]
                    assertEquals(piece.cutLength,c.end-c.start)
                    assertTrue(piece.sourceAcross>=0 && piece.sourceAcross+piece.visibleWidth<=spec.width)
                    end=c.end
                }
                assertEquals(roll.capacity,end+roll.remaining)
            }
        }
    }
}
