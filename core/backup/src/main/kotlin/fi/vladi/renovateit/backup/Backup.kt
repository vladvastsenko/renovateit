package fi.vladi.renovateit.backup

import fi.vladi.renovateit.geometry.PlanCodec
import fi.vladi.renovateit.tiles.TileSavedCodec
import fi.vladi.renovateit.flooring.FloorSavedCodec
import fi.vladi.renovateit.wallpaper.PaperSavedCodec
import fi.vladi.renovateit.painting.PaintSavedCodec
import fi.vladi.renovateit.shopping.ShoppingCodec
import java.io.*
import fi.vladi.renovateit.math.CatalogCodec
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.*

data class BackupSettings(val language:String,val chosen:Boolean,val units:String,val storeCountry:String?=null,val preferredName:String?=null){
    init { require(language in setOf("en","fi","ru","et","sv","nb","da","de","fr","es","it","pl","lt","lv") && units in setOf("METRIC","IMPERIAL")); require(storeCountry==null||storeCountry.isEmpty()||storeCountry in fi.vladi.renovateit.math.EuropeanRetailers.countries); require(preferredName==null||fi.vladi.renovateit.math.PersonalGreeting.cleanName(preferredName)==preferredName) }
}
data class BackupCalculation(val kind:String,val surface:Int,val payload:String)
data class BackupHistory(val calculation:BackupCalculation,val savedAt:Long)
data class BackupRoom(val id:String,val name:String,val plan:String?,val calculations:List<BackupCalculation>,val history:List<BackupHistory>)
data class BackupProject(val id:String,val name:String,val createdAt:Long,val updatedAt:Long,val template:Boolean,val rooms:List<BackupRoom>,val shopping:String?)
data class BackupData(val settings:BackupSettings,val projects:List<BackupProject>,val catalog:String?=null)
object BackupArchive {
    const val VERSION=4
    private fun version(data:BackupData)=when{data.settings.preferredName!=null->4;data.settings.storeCountry!=null->3;else->2}
    const val MAX_BYTES=32*1024*1024
    private const val MAX_PROJECTS=500
    private const val MAX_ROOMS=5000
    private const val MAX_RECORDS=50000
    private fun validId(s:String)=s.matches(Regex("[A-Za-z0-9_-]{1,120}"))
    private fun name(s:String)=require(s.isNotBlank() && s.length<=120)
    // Saved decimals normally use plain notation. Bound scale and precision
    // before remapping or recalculating any untrusted archive data.
    private fun decimal(vararg values:BigDecimal){
        for(v in values)require(v.precision()<=64 && v.scale() in -12..24){"Unsupported decimal precision"}
    }
    private fun validate(c:BackupCalculation){
        require(c.surface in -1..127 && c.payload.length in 1..64000)
        if(c.kind!="tiles")require(c.surface==-1)
        when(c.kind){
            "paneling"->fi.vladi.renovateit.geometry.PanelCodec.decode(c.payload)
            "room_position"->fi.vladi.renovateit.geometry.RoomPositionCodec.decode(c.payload)
            "equipment"->fi.vladi.renovateit.geometry.EquipmentCodec.decode(c.payload)
            "room_type"->fi.vladi.renovateit.geometry.RoomKind.valueOf(c.payload)
            "waterproofing"->fi.vladi.renovateit.tiles.WaterproofCodec.decode(c.payload)
            "tiles"->TileSavedCodec.decode(c.payload).spec.let{decimal(it.reserve,it.packPrice)}
            "flooring"->FloorSavedCodec.decode(c.payload).spec.let{decimal(it.reserve,it.packPrice,it.underlayPackM2,it.underlayPrice,it.skirtingPrice)}
            "wallpaper"->PaperSavedCodec.decodeAll(c.payload).forEach{v->v.spec.let{decimal(it.reserve,it.rollPrice,it.glueGramsM2,it.gluePackKg,it.gluePrice)}}
            "painting"->PaintSavedCodec.decode(c.payload).coatings.forEach{v->decimal(v.rate,v.reserve);v.cans.forEach{decimal(it.price)}}
            else->error("Unsupported calculation")
        }
    }
    fun validate(data:BackupData){
        data.catalog?.let(CatalogCodec::decode)
        require(data.projects.size<=MAX_PROJECTS && data.projects.map{it.id}.distinct().size==data.projects.size)
        val roomIds=mutableSetOf<String>();var records=0
        for(p in data.projects){
            require(validId(p.id) && p.createdAt>=0 && p.updatedAt>=0);name(p.name)
            p.shopping?.let{raw->val state=ShoppingCodec.decode(raw);state.rows.values.forEach{decimal(it.inventory)};state.extras.forEach{decimal(it.price)}}
            for(r in p.rooms){
                if(Thread.currentThread().isInterrupted)throw InterruptedException()
                require(validId(r.id) && roomIds.add(r.id) && roomIds.size<=MAX_ROOMS);name(r.name)
                r.plan?.let(PlanCodec::decode)
                require(r.calculations.size<=137 && r.calculations.map{it.kind to it.surface}.distinct().size==r.calculations.size)
                require(r.history.groupingBy{it.calculation.kind to it.calculation.surface}.eachCount().values.all{it<=20})
                records+=r.calculations.size+r.history.size;require(records<=MAX_RECORDS)
                r.calculations.forEach(::validate)
                r.history.forEach{require(it.savedAt>=0);validate(it.calculation)}
            }
        }
    }
    private fun sha(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
    private class LimitedOutput:ByteArrayOutputStream(){
        override fun write(b:Int){require(count<MAX_BYTES);super.write(b)}
        override fun write(b:ByteArray,off:Int,len:Int){require(len<=MAX_BYTES-count);super.write(b,off,len)}
    }
    private fun DataOutputStream.str(v:String){val b=v.toByteArray(Charsets.UTF_8);require(b.size<=4_000_000);writeInt(b.size);write(b)}
    private fun DataOutputStream.optional(v:String?){writeBoolean(v!=null);if(v!=null)str(v)}
    private fun DataOutputStream.calc(c:BackupCalculation){str(c.kind);writeInt(c.surface);str(c.payload)}
    private fun DataInputStream.str():String{
        val n=readInt();require(n in 0..4_000_000 && n<=available())
        val b=ByteArray(n);readFully(b)
        return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
    }
    private fun DataInputStream.flag():Boolean=when(readUnsignedByte()){0->false;1->true;else->error("Invalid boolean")}
    private fun DataInputStream.optional()=if(flag())str()else null
    private fun DataInputStream.count(max:Int)=readInt().also{require(it in 0..max)}
    private fun DataInputStream.calc()=BackupCalculation(str(),readInt(),str())
    private fun encode(data:BackupData):ByteArray{
        validate(data)
        val out=LimitedOutput()
        DataOutputStream(out).use{d->
            val v=version(data);d.writeInt(v);d.str(data.settings.language);d.writeBoolean(data.settings.chosen);d.str(data.settings.units)
            if(v==3)d.str(requireNotNull(data.settings.storeCountry))
            if(v>=4){d.optional(data.settings.storeCountry);d.optional(data.settings.preferredName)}
            d.writeInt(data.projects.size)
            for(p in data.projects){
                d.str(p.id);d.str(p.name);d.writeLong(p.createdAt);d.writeLong(p.updatedAt);d.writeBoolean(p.template);d.optional(p.shopping)
                d.writeInt(p.rooms.size)
                for(r in p.rooms){
                    d.str(r.id);d.str(r.name);d.optional(r.plan);d.writeInt(r.calculations.size);r.calculations.forEach{d.calc(it)}
                    d.writeInt(r.history.size);r.history.forEach{d.calc(it.calculation);d.writeLong(it.savedAt)}
                }
            }
            d.optional(data.catalog)
        }
        return out.toByteArray()
    }
    private fun decode(bytes:ByteArray,manifestVersion:Int):BackupData{
        DataInputStream(ByteArrayInputStream(bytes)).use{d->
            val version=d.readInt();require(version==manifestVersion && version in 1..VERSION)
            val settings=BackupSettings(d.str(),d.flag(),d.str(),when(version){3->d.str();4->d.optional();else->null},if(version>=4)d.optional()else null)
            var rooms=0;var records=0
            val projects=List(d.count(MAX_PROJECTS)){
                val id=d.str();val name=d.str();val created=d.readLong();val updated=d.readLong();val template=d.flag();val shopping=d.optional()
                val roomList=List(d.count(MAX_ROOMS-rooms).also{rooms+=it}){
                    val rid=d.str();val rn=d.str();val plan=d.optional()
                    val calcs=List(d.count(minOf(137,MAX_RECORDS-records)).also{records+=it}){d.calc()}
                    val history=List(d.count(minOf(2620,MAX_RECORDS-records)).also{records+=it}){BackupHistory(d.calc(),d.readLong())}
                    BackupRoom(rid,rn,plan,calcs,history)
                }
                BackupProject(id,name,created,updated,template,roomList,shopping)
            }
            val catalog=if(version>=2)d.optional()else null
            require(d.available()==0);return BackupData(settings,projects,catalog).also(::validate)
        }
    }
    // A strict two-entry ZIP. No filesystem extraction, symlinks or caller-provided paths.
    // STORED entries permit exact bounds and reject data descriptors, compression bombs and trailing data.
    fun write(data:BackupData,out:OutputStream){
        val bytes=encode(data)
        val manifest="RenovateIt\n${version(data)}\n${bytes.size}\n${sha(bytes)}\n".toByteArray(Charsets.US_ASCII)
        ZipOutputStream(out).use{z->
            for((name,b) in listOf("manifest.txt" to manifest,"projects.bin" to bytes)){
                val entry=ZipEntry(name);entry.method=ZipEntry.STORED;entry.size=b.size.toLong();entry.compressedSize=entry.size;entry.crc=CRC32().apply{update(b)}.value
                z.putNextEntry(entry);z.write(b);z.closeEntry()
            }
        }
    }
    // Validate local headers AND central directory using ZipFile on a bounded temporary
    // file supplied by the Android caller. This detects missing/truncated central records.
    private fun verifyDirectory(file:File){
        RandomAccessFile(file,"r").use{r->
            fun u16()=java.lang.Short.toUnsignedInt(java.lang.Short.reverseBytes(r.readShort()))
            fun u32()=Integer.toUnsignedLong(Integer.reverseBytes(r.readInt()))
            require(r.length()>=22)
            val end=r.length()-22
            r.seek(end);require(u32()==0x06054b50L)
            require(u16()==0 && u16()==0 && u16()==2 && u16()==2)
            val size=u32();val offset=u32()
            require(u16()==0 && size in 1..65536 && offset+size==end)
            // Bound directory entries before ZipFile builds its index; no ZIP64,
            // split disks, descriptors, encryption, or unreferenced local data.
            var expectedLocal=0L
            r.seek(offset)
            for(name in listOf("manifest.txt","projects.bin")){
                require(u32()==0x02014b50L)
                r.skipBytes(4)
                val flags=u16();require(flags==0 || flags==2048)
                require(u16()==0);r.skipBytes(4)
                val crc=u32();val compressed=u32();val length=u32()
                require(compressed==length && length in 1..MAX_BYTES.toLong())
                val n=u16();val extra=u16();val comment=u16()
                require(n==name.length && extra<=4096 && comment==0 && u16()==0)
                r.skipBytes(6);val local=u32();require(local==expectedLocal)
                val nameBytes=ByteArray(n);r.readFully(nameBytes);require(String(nameBytes,Charsets.US_ASCII)==name)
                r.skipBytes(extra);val next=r.filePointer
                require(next<=end)
                r.seek(local);require(u32()==0x04034b50L);r.skipBytes(2)
                require(u16()==flags && u16()==0);r.skipBytes(4)
                require(u32()==crc && u32()==compressed && u32()==length)
                val localName=u16();val localExtra=u16()
                require(localName==n && localExtra<=4096)
                val localBytes=ByteArray(localName);r.readFully(localBytes);require(localBytes.contentEquals(nameBytes))
                expectedLocal=r.filePointer+localExtra+length
                require(expectedLocal<=offset)
                r.seek(next)
            }
            require(r.filePointer==end && expectedLocal==offset)
        }
    }
    fun read(file:File):BackupData{
        require(file.length() in 1..(MAX_BYTES+65536L))
        verifyDirectory(file)
        ZipFile(file).use{z->
            val entries=z.entries().toList()
            require(entries.size==2 && entries.map{it.name}.toSet()==setOf("manifest.txt","projects.bin"))
            fun readEntry(name:String,max:Int):ByteArray{
                val e=requireNotNull(z.getEntry(name))
                require(!e.isDirectory && e.method==ZipEntry.STORED && e.size in 1..max.toLong() && e.compressedSize==e.size)
                val b=z.getInputStream(e).use{input->
                    val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
                    while(true){if(Thread.currentThread().isInterrupted)throw InterruptedException();val n=input.read(buffer);if(n<0)break;require(n<=max-out.size());out.write(buffer,0,n)}
                    out.toByteArray()
                }
                require(b.size.toLong()==e.size && CRC32().apply{update(b)}.value==e.crc);return b
            }
            val m=readEntry("manifest.txt",256).toString(Charsets.US_ASCII).split('\n')
            require(m.size==5 && m[0]=="RenovateIt" && m[1] in (1..VERSION).map{it.toString()} && m[4].isEmpty())
            val bytes=readEntry("projects.bin",MAX_BYTES)
            require(m[2]==bytes.size.toString() && m[3]==sha(bytes))
            // Independently check local entry names, data, CRC and order.
            ZipInputStream(file.inputStream()).use{input->
                for((name,b) in listOf("manifest.txt" to m.joinToString("\n").toByteArray(Charsets.US_ASCII),"projects.bin" to bytes)){
                    val e=requireNotNull(input.nextEntry);require(e.name==name && e.method==ZipEntry.STORED && e.size==b.size.toLong())
                    val buffer=ByteArray(8192);var offset=0
                    while(true){val n=input.read(buffer);if(n<0)break;require(n<=b.size-offset);for(i in 0 until n)require(buffer[i]==b[offset+i]);offset+=n}
                    require(offset==b.size);input.closeEntry()
                }
                require(input.nextEntry==null)
            }
            return decode(bytes,m[1].toInt())
        }
    }
    fun stage(input:InputStream,file:File){
        try{
            file.outputStream().use{out->val b=ByteArray(8192);var total=0L
                while(true){if(Thread.currentThread().isInterrupted)throw InterruptedException();val n=input.read(b);if(n<0)break;total+=n;require(total<=MAX_BYTES+65536L);out.write(b,0,n)}
            }
        }catch(e:Exception){file.delete();throw e}
    }
}
