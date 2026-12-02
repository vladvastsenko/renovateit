package fi.vladi.renovateit.database
import androidx.room.Room
import fi.vladi.renovateit.geometry.RoomPlan
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ProjectDatabaseTest {
    @Test fun currencyCannotRelabelSavedCalculation()=runBlocking{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,ProjectDatabase::class.java).build()
        try{
            val repo=ProjectRepository(db.projects())
            val p=repo.create("Apartment")
            val market=fi.vladi.renovateit.math.ProjectMarket("PL","PLN")
            repo.setMarket(p,market);repo.addRoom(p,"Kitchen")
            val r=repo.rooms(p).first().single().id
            repo.saveTileCalculation(r,-1,"floor")
            assertTrue(runCatching{repo.setMarket(p,market.copy(currency="EUR"))}.isFailure)
            repo.setMarket(p,market.copy(country="DE"))
            val copy=repo.duplicateProject(p,"Copy")
            assertEquals(repo.snapshot(p).shopping,repo.snapshot(copy).shopping)
            val another=repo.create("EUR")
            assertTrue(runCatching{repo.duplicateRoom(r,another,"Invalid copy")}.isFailure)
        }finally{db.close()}
    }
    @Test fun createRenameAndCascade() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ctx, ProjectDatabase::class.java).build()
        try {
            val repo = ProjectRepository(db.projects())
            val id = repo.create("Home")
            repo.rename(id, "Apartment")
            assertEquals("Apartment", repo.projects.first().single().name)
            repo.addRoom(id, "Kitchen")
            assertEquals(1, repo.rooms(id).first().size)
            val roomId = repo.rooms(id).first().single().id
            val plan = RoomPlan.rectangle(4_000_000, 3_000_000, 2_500_000)
            repo.savePlan(roomId, plan)
            assertEquals(plan, repo.loadPlan(roomId))
            repo.saveTileCalculation(roomId,-1,"floor")
            repo.saveTileCalculation(roomId,0,"wall")
            assertEquals("floor",repo.loadTileCalculation(roomId,-1))
            assertEquals("wall",repo.loadTileCalculation(roomId,0))
            repo.delete(id)
            assertTrue(repo.projects.first().isEmpty())
            assertTrue(repo.rooms(id).first().isEmpty())
            assertNull(repo.loadPlan(roomId))
            assertNull(repo.loadTileCalculation(roomId,-1))
        } finally { db.close() }
    }
    @Test fun snapshotCopyHistoryAndShopping()=runBlocking{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,ProjectDatabase::class.java).build()
        try{
            val repo=ProjectRepository(db.projects())
            val p=repo.create("Apartment");repo.addRoom(p,"Kitchen")
            val r=repo.rooms(p).first().single().id
            val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
            repo.savePlan(r,plan);repo.saveTileCalculation(r,-1,"first");repo.saveTileCalculation(r,-1,"second")
            repo.saveRoomCalculation(r,"painting","paint")
            val history=repo.history(r);assertEquals("first",history.single().payload)
            repo.restoreHistory(history.single().id);assertEquals("first",repo.loadTileCalculation(r,-1))
            repo.archiveCalculation(r,"tiles",-1);assertNull(repo.loadTileCalculation(r,-1))
            assertEquals(1,repo.currentCalculations(r).size)
            repo.restoreHistory(repo.history(r).first{it.payload=="first"}.id)
            assertEquals("first",repo.loadTileCalculation(r,-1))
            repo.saveShopping(p,"1")
            val snap=repo.snapshot(p);assertEquals("1",snap.shopping);assertEquals("first",snap.rooms.single().tiles.single().payload)
            val copy=repo.duplicateProject(p,"Template",true);val copied=repo.snapshot(copy)
            assertTrue(copied.project.template);assertNull(copied.shopping)
            val cr=copied.rooms.single().room.id;assertNotEquals(r,cr)
            assertEquals(plan,repo.loadPlan(cr));assertEquals("paint",repo.loadRoomCalculation(cr,"painting"));assertTrue(repo.history(cr).isEmpty())
            repo.duplicateRoom(cr,copy,"Other");assertEquals(2,repo.snapshot(copy).rooms.size)
            repo.delete(p);assertTrue(repo.history(r).isEmpty());assertEquals(2,repo.snapshot(copy).rooms.size)
        }finally{db.close()}
    }
    @Test fun backupSnapshotImportAndRollback()=runBlocking{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,ProjectDatabase::class.java).build()
        try{
            val repo=ProjectRepository(db.projects())
            val p=repo.create("Existing");repo.addRoom(p,"Kitchen");val r=repo.rooms(p).first().single().id
            val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
            repo.savePlan(r,plan);repo.saveTileCalculation(r,-1,"old");repo.saveTileCalculation(r,-1,"new")
            repo.saveShopping(p,"1")
            val original=repo.backupSnapshots().single();assertEquals("old",original.rooms.single().history.single().payload)
            val copy=ProjectSnapshot(original.project.copy(id="copy"),original.rooms.map{v->
                RoomSnapshot(v.room.copy(id="roomcopy",projectId="copy"),v.plan,v.tiles.map{it.copy(roomId="roomcopy")},emptyList(),v.history.map{it.copy(id="historycopy",roomId="roomcopy")})
            },"state")
            try{repo.importSnapshots(listOf(copy,original));fail("Expected duplicate key")}catch(_:Exception){}
            assertEquals(listOf(original),repo.backupSnapshots())
            repo.importSnapshots(listOf(copy));assertEquals(copy,repo.snapshot("copy"))
            assertEquals(original,repo.snapshot(p))
        }finally{db.close()}
    }
    @Test fun recalculationCommitsPlanAndPayloadsTogetherAndRejectsConcurrentChanges()=runBlocking{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,ProjectDatabase::class.java).build()
        try{
            val repo=ProjectRepository(db.projects())
            val p=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
            val (_,r)=repo.createWithPlan("Home","Room",p)
            repo.saveTileCalculation(r,0,"old")
            val old=repo.currentCalculations(r)
            val next=p.copy(openings=listOf(fi.vladi.renovateit.geometry.Opening(0,0,800_000,0,2_000_000,fi.vladi.renovateit.geometry.OpeningKind.DOOR)))
            repo.replacePlanAndCalculations(r,p,old,next,old.map{it.copy(payload="new")})
            assertEquals(next,repo.loadPlan(r));assertEquals("new",repo.loadTileCalculation(r,0))
            assertEquals("old",repo.history(r).single().payload)
            try{repo.replacePlanAndCalculations(r,p,old,p,old);fail("Concurrent change accepted")}catch(_:IllegalStateException){}
            assertEquals(next,repo.loadPlan(r));assertEquals("new",repo.loadTileCalculation(r,0))
        }finally{db.close()}
    }
    @Test fun confirmedFinishReplacementArchivesOldAndRejectsChangedSnapshot()=runBlocking{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,ProjectDatabase::class.java).build()
        try{
            val repo=ProjectRepository(db.projects())
            val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
            val (_,r)=repo.createWithPlan("Home","Room",plan)
            repo.saveTileCalculation(r,-1,"old floor");repo.saveTileCalculation(r,0,"wall")
            val old=repo.currentCalculations(r)
            val removal=old.single{it.surface==-1}
            val update=CalculationHistoryEntity("",r,"flooring",-1,"new floor",0)
            repo.applyFinishAssignments(r,plan,old,listOf(update),listOf(removal))
            assertNull(repo.loadTileCalculation(r,-1))
            assertEquals("wall",repo.loadTileCalculation(r,0))
            assertEquals("new floor",repo.loadRoomCalculation(r,"flooring"))
            assertEquals("old floor",repo.history(r).single().payload)
            try{repo.applyFinishAssignments(r,plan,old,listOf(update),listOf(removal));fail("Stale comparison accepted")}catch(_:IllegalStateException){}
            assertEquals("wall",repo.loadTileCalculation(r,0))
        }finally{db.close()}
    }
    @Test fun roomTypesPersistAcrossCopyAndDuplicateNames()=runBlocking{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,ProjectDatabase::class.java).build()
        try{
            val repo=ProjectRepository(db.projects())
            val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
            val (p,r)=repo.createWithPlan("Apartment","Bath",plan,fi.vladi.renovateit.geometry.RoomKind.BATHROOM)
            repeat(12){repo.addRoom(p,"Other",fi.vladi.renovateit.geometry.RoomKind.OTHER)}
            assertEquals(13,repo.rooms(p).first().size)
            assertEquals(fi.vladi.renovateit.geometry.RoomKind.BATHROOM,repo.roomKind(r))
            val copy=repo.duplicateRoom(r,p,"Bath 2")
            assertEquals(repo.roomKind(r),repo.roomKind(copy))
            assertTrue(repo.currentCalculations(copy).isEmpty())
            assertEquals(plan,repo.loadPlan(copy))
        }finally{db.close()}
    }
}
