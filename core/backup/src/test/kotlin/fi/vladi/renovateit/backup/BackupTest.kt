package fi.vladi.renovateit.backup
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.*
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import java.math.BigDecimal
class BackupTest{
    private val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
    private val tile=BackupCalculation("tiles",-1,TileSavedCodec.encode(SavedTile(TileSpec(500_000,500_000,0,0,0,5,BigDecimal.ZERO,BigDecimal.TEN),Placement(),TileSavedCodec.fingerprint(plan))))
    private val data=BackupData(BackupSettings("ru",true,"METRIC"),listOf(BackupProject("p","Квартира",1,2,true,listOf(BackupRoom("r","Кухня",PlanCodec.encode(plan),listOf(tile),listOf(BackupHistory(tile,3)))),"1")))
    private fun file(block:(File)->Unit){val f=File.createTempFile("backup",".zip");try{block(f)}finally{f.delete()}}
    private fun rejected(action:()->Unit){try{action();fail("Accepted invalid archive")}catch(_:Exception){}}
    @Test fun roundTrip()=file{f->BackupArchive.write(data,f.outputStream());assertEquals(data,BackupArchive.read(f))}
    @Test fun emptyProjects()=file{f->val d=data.copy(projects=emptyList());BackupArchive.write(d,f.outputStream());assertEquals(d,BackupArchive.read(f))}
    @Test fun truncation()=file{f->BackupArchive.write(data,f.outputStream());val b=f.readBytes();f.writeBytes(b.copyOf(b.size-30));rejected{BackupArchive.read(f)}}
    @Test fun corruption()=file{f->BackupArchive.write(data,f.outputStream());val b=f.readBytes();b[b.size/3]=(b[b.size/3].toInt() xor 1).toByte();f.writeBytes(b);rejected{BackupArchive.read(f)}}
    @Test fun zipSlip()=file{f->ZipOutputStream(f.outputStream()).use{z->z.putNextEntry(ZipEntry("../projects.bin"));z.write(byteArrayOf(1));z.closeEntry()};rejected{BackupArchive.read(f)}}
    @Test fun compressedRejected()=file{f->ZipOutputStream(f.outputStream()).use{z->for(n in listOf("manifest.txt","projects.bin")){z.putNextEntry(ZipEntry(n));z.write(ByteArray(100000));z.closeEntry()}};rejected{BackupArchive.read(f)}}
    @Test fun badPayload()=file{f->val p=data.projects.single();val r=p.rooms.single();rejected{BackupArchive.write(data.copy(projects=listOf(p.copy(rooms=listOf(r.copy(calculations=listOf(tile.copy(payload="bad"))))))),f.outputStream())}}
    @Test fun duplicateIds()=file{f->rejected{BackupArchive.write(data.copy(projects=data.projects+data.projects),f.outputStream())}}
    @Test fun oversizedInput()=file{f->val stream=object:InputStream(){var remaining=BackupArchive.MAX_BYTES+65537;override fun read():Int=if(remaining-- >0)0 else -1;override fun read(b:ByteArray,off:Int,len:Int):Int{if(remaining<=0)return -1;val n=minOf(remaining,len);remaining-=n;return n}}
        rejected{BackupArchive.stage(stream,f)};assertFalse(f.exists())}
}
