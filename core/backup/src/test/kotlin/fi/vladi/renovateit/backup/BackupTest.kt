package fi.vladi.renovateit.backup
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.*
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import java.math.BigDecimal
import fi.vladi.renovateit.shopping.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*
class BackupTest{
    private val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
    private val tile=BackupCalculation("tiles",-1,TileSavedCodec.encode(SavedTile(TileSpec(500_000,500_000,0,0,0,5,BigDecimal.ZERO,BigDecimal.TEN),Placement(),TileSavedCodec.fingerprint(plan))))
    private val data=BackupData(BackupSettings("ru",true,"METRIC"),listOf(BackupProject("p","Квартира",1,2,true,listOf(BackupRoom("r","Кухня",PlanCodec.encode(plan),listOf(tile),listOf(BackupHistory(tile,3)))),"1")))
    private fun file(block:(File)->Unit){val f=File.createTempFile("backup",".zip");try{block(f)}finally{f.delete()}}
    private fun rejected(action:()->Unit){try{action();fail("Accepted invalid archive")}catch(_:Exception){}}
    @Test fun confirmedAccessoryPurchaseFollowsRoomOnZipCopy()=file{f->
        val p=data.projects.single()
        fun source(p:BackupProject)=DemandEngine.collect(p.rooms.map{r->SourceRoom(r.id,r.name,r.plan,r.calculations.map{SavedCalculation(r.id,r.name,it.kind,it.surface,it.payload)})})
        val old=source(p).accessories!!.single{it.suggestion.kind==AccessoryKind.TILE_ADHESIVE}
        val purchase=Extra(old.key,"Glue",3,BigDecimal.TEN,true)
        val stale=Extra(old.key+"old","Old glue",2,BigDecimal.ONE)
        BackupArchive.write(data.copy(projects=listOf(p.copy(shopping=ShoppingCodec.encode(ShoppingState(extras=listOf(purchase,stale)))))),f.outputStream())
        val copied=BackupRemap.copy(BackupArchive.read(f).projects.single())
        val next=source(copied)
        val newRef=next.accessories!!.single{it.suggestion.kind==AccessoryKind.TILE_ADHESIVE}
        val restored=ShoppingCodec.decode(copied.shopping!!)
        assertNotEquals(old.key,newRef.key)
        assertEquals(purchase.copy(id=newRef.key),restored.extras.first())
        assertEquals(stale,restored.extras.last())
        val warnings=ShoppingEngine.calculate(next,restored).warnings
        assertTrue(warnings.none{it.source=="Glue"})
        assertTrue(warnings.any{it.source=="Old glue"&&it.issue==Issue.STALE})
    }
    @Test fun preferredNameRoundTripAndLegacySettings()=file{f->
        for(name in listOf("Алекс","Anne-Marie","")){
            val selected=data.copy(settings=data.settings.copy(storeCountry="EE",preferredName=name))
            BackupArchive.write(selected,f.outputStream());assertEquals(selected,BackupArchive.read(f))
        }
        val old=data.copy(settings=data.settings.copy(storeCountry="EE"))
        BackupArchive.write(old,f.outputStream());assertEquals(old,BackupArchive.read(f));assertNull(BackupArchive.read(f).settings.preferredName)
    }
    @Test fun storeCountrySurvivesZipAndOldArchivesRemainReadable()=file{f->
        val selected=data.copy(settings=data.settings.copy(storeCountry="EE"))
        BackupArchive.write(selected,f.outputStream());assertEquals(selected,BackupArchive.read(f))
        BackupArchive.write(data,f.outputStream());assertNull(BackupArchive.read(f).settings.storeCountry)
    }
    @Test fun readLegacyV1Archive()=file{f->
        BackupArchive.write(data.copy(catalog=null),f.outputStream())
        val old=java.util.zip.ZipFile(f).use{z->z.getInputStream(z.getEntry("projects.bin")).use{it.readBytes()}}
        // Version 1 had the same project fields but no trailing optional catalogue.
        val payload=old.copyOf(old.size-1)
        java.nio.ByteBuffer.wrap(payload).putInt(1)
        val hash=java.security.MessageDigest.getInstance("SHA-256").digest(payload).joinToString(""){ "%02x".format(it.toInt() and 255) }
        val manifest=("RenovateIt\n1\n"+payload.size+"\n"+hash+"\n").toByteArray(Charsets.US_ASCII)
        java.util.zip.ZipOutputStream(f.outputStream()).use{z->
            for((name,bytes) in listOf("manifest.txt" to manifest,"projects.bin" to payload)){
                val e=java.util.zip.ZipEntry(name);e.method=java.util.zip.ZipEntry.STORED;e.size=bytes.size.toLong();e.compressedSize=e.size
                e.crc=java.util.zip.CRC32().apply{update(bytes)}.value
                z.putNextEntry(e);z.write(bytes);z.closeEntry()
            }
        }
        assertEquals(data.copy(catalog=null),BackupArchive.read(f))
    }
    @Test fun wallpaperGroupsSurviveBackupAndCopy()=file{f->
        val spec=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,BigDecimal.ZERO,BigDecimal.TEN,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO)
        val hash=PaperSavedCodec.fingerprint(plan)
        val groups=listOf(SavedPaper(spec,listOf(0,2),hash),SavedPaper(spec.copy(width=530_000),listOf(1,3),hash))
        val paper=BackupCalculation("wallpaper",-1,PaperSavedCodec.encodeAll(groups))
        val project=data.projects.single().let{p->p.copy(rooms=listOf(p.rooms.single().copy(calculations=listOf(paper))),shopping=null)}
        val d=data.copy(projects=listOf(project))
        BackupArchive.write(d,f.outputStream());assertEquals(d,BackupArchive.read(f))
        val copy=BackupRemap.copy(BackupArchive.read(f).projects.single())
        assertEquals(groups,PaperSavedCodec.decodeAll(copy.rooms.single().calculations.single().payload))
    }
    @Test fun savedProductIdentitySurvivesZipAndCatalogueRemoval()=file{f->
        val product=fi.vladi.renovateit.math.CatalogIdentity("catalog-1","Test brand · Article 100","0012345678905")
        val item=TileSavedCodec.decode(tile.payload).copy(product=product)
        val calc=tile.copy(payload=TileSavedCodec.encode(item))
        val project=data.projects.single().let{p->p.copy(rooms=listOf(p.rooms.single().copy(calculations=listOf(calc))),shopping=null)}
        val snapshot=data.copy(projects=listOf(project),catalog="")
        BackupArchive.write(snapshot,f.outputStream())
        val restored=BackupArchive.read(f)
        assertEquals(snapshot,restored)
        assertEquals(product,TileSavedCodec.decode(restored.projects.single().rooms.single().calculations.single().payload).product)
    }
    @Test fun paintIdentitySurvivesZip()=file{f->
        val product=fi.vladi.renovateit.math.CatalogIdentity("paint-1","Brand · Paint","0012345678905")
        val coating=Coating("Brand · Paint",0xffffff,ProductKind.PAINT,listOf(0),2,BigDecimal.TEN,RateUnit.M2_PER_L,BigDecimal.ZERO,listOf(Can(9000,BigDecimal.TEN)),Goal.COST,product=product)
        val saved=SavedPaint(listOf(coating),false,PaintSavedCodec.fingerprint(plan))
        val calc=BackupCalculation("painting",-1,PaintSavedCodec.encode(saved))
        val project=data.projects.single().let{p->p.copy(rooms=listOf(p.rooms.single().copy(calculations=listOf(calc))),shopping=null)}
        val snapshot=data.copy(projects=listOf(project),catalog="")
        BackupArchive.write(snapshot,f.outputStream());assertEquals(snapshot,BackupArchive.read(f))
        assertEquals(product,PaintSavedCodec.decode(BackupArchive.read(f).projects.single().rooms.single().calculations.single().payload).coatings.single().product)
    }
    @Test fun mixedSurfacesSurviveZipAndCopyWithoutOverlap()=file{f->
        val hash=TileSavedCodec.fingerprint(plan)
        fun identity(id:String)=fi.vladi.renovateit.math.CatalogIdentity(id,"Product "+id)
        val floorTile=TileSavedCodec.decode(tile.payload).copy(product=identity("floor"))
        val wallTile=floorTile.copy(spec=floorTile.spec.copy(width=300_000,height=600_000),product=identity("wall"))
        val paper=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,BigDecimal.ZERO,BigDecimal.TEN,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO)
        val paperGroups=listOf(SavedPaper(paper,listOf(1),hash,identity("paperA")),SavedPaper(paper.copy(width=530_000),listOf(2),hash,identity("paperB")))
        val coating=Coating("Paint",0xffffff,ProductKind.PAINT,listOf(3,-1),2,BigDecimal.TEN,RateUnit.M2_PER_L,BigDecimal.ZERO,listOf(Can(9000,BigDecimal.TEN)),Goal.COST,product=identity("paint"))
        val paint=SavedPaint(listOf(coating,coating.copy(kind=ProductKind.PRIMER,surfaces=listOf(1,2,3),product=identity("primer"))),false,hash)
        val calcs=listOf(tile.copy(payload=TileSavedCodec.encode(floorTile)),BackupCalculation("tiles",0,TileSavedCodec.encode(wallTile)),
            BackupCalculation("wallpaper",-1,PaperSavedCodec.encodeAll(paperGroups)),BackupCalculation("painting",-1,PaintSavedCodec.encode(paint)))
        val board=FloorSpec(1_000_000,200_000,0,0,0,0,0,0,5,BigDecimal.ZERO,BigDecimal.TEN)
        val another=BackupRoom("room2","Bedroom",PlanCodec.encode(plan),listOf(BackupCalculation("flooring",-1,FloorSavedCodec.encode(SavedFloor(board,hash,identity("board"))))),emptyList())
        val project=data.projects.single().let{p->p.copy(rooms=listOf(p.rooms.single().copy(calculations=calcs),another),shopping=null)}
        val snapshot=data.copy(projects=listOf(project),catalog="")
        BackupArchive.write(snapshot,f.outputStream());assertEquals(snapshot,BackupArchive.read(f))
        val copied=BackupRemap.copy(BackupArchive.read(f).projects.single())
        fun demands(v:BackupProject)=DemandEngine.collect(v.rooms.map{r->SourceRoom(r.id,r.name,r.plan,r.calculations.map{SavedCalculation(r.id,r.name,it.kind,it.surface,it.payload)})})
        val before=demands(project);val after=demands(copied)
        assertTrue(before.warnings.toString(),before.warnings.isEmpty());assertTrue(after.warnings.isEmpty())
        assertEquals(7,after.demands.size)
        assertEquals(before.demands.map{it.name to it.need},after.demands.map{it.name to it.need})
        assertEquals(ShoppingEngine.calculate(before,ShoppingState()).total,ShoppingEngine.calculate(after,ShoppingState()).total)
        assertEquals(listOf(paperGroups.last()),PaperSavedCodec.removeSurface(paperGroups,1))
        val reduced=PaintAssignments.removeFinish(paint.coatings,3)
        assertEquals(listOf(-1),reduced.first().surfaces);assertEquals(paint.coatings.last(),reduced.last())
    }
    @Test fun openingsAndSelectedWallsSurviveZipAndRecalculation()=file{f->
        val door=Opening(0,200_000,900_000,0,2_000_000,OpeningKind.DOOR)
        val window=Opening(2,500_000,800_000,900_000,1_000_000,OpeningKind.WINDOW)
        val updated=OpeningEdits.put(OpeningEdits.put(plan,null,door),null,window)
        val hash=TileSavedCodec.fingerprint(updated)
        val tileSpec=TileSavedCodec.decode(tile.payload).spec
        val walls=listOf(0,2)
        val tileCalcs=walls.map{i->BackupCalculation("tiles",i,TileSavedCodec.encode(SavedTile(tileSpec,Placement(),hash)))}
        val paperSpec=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,BigDecimal.ZERO,BigDecimal.TEN,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO)
        val paper=SavedPaper(paperSpec,listOf(1,3),hash)
        val calcs=tileCalcs+BackupCalculation("wallpaper",-1,PaperSavedCodec.encodeAll(listOf(paper)))
        val project=data.projects.single().let{it.copy(rooms=listOf(it.rooms.single().copy(plan=PlanCodec.encode(updated),calculations=calcs)),shopping=null)}
        val snapshot=data.copy(projects=listOf(project))
        BackupArchive.write(snapshot,f.outputStream())
        val restored=BackupArchive.read(f);assertEquals(snapshot,restored)
        val room=restored.projects.single().rooms.single()
        val p=PlanCodec.decode(requireNotNull(room.plan))
        assertEquals(listOf(door,window),p.openings)
        assertEquals(walls,room.calculations.filter{it.kind=="tiles"}.map{it.surface})
        assertEquals(listOf(1,3),PaperSavedCodec.decodeAll(room.calculations.last().payload).single().walls)
        // The same wall geometry is used in the PDF, tile and paint previews.
        assertEquals(3.2,TileSurface.wall(p,0).area/1e12,1e-8)
        assertEquals(4.2,TileSurface.wall(p,2).area/1e12,1e-8)
        assertEquals(3.2,PaintEngine.surfaces(p).first{it.id==0}.areaM2.toDouble(),1e-8)
        assertEquals(7.4,WallpaperEngine.calculate(p,paperSpec,walls).netM2,1e-8)
        val source=DemandEngine.collect(listOf(SourceRoom(room.id,room.name,room.plan,room.calculations.map{SavedCalculation(room.id,room.name,it.kind,it.surface,it.payload)})))
        assertTrue(source.warnings.toString(),source.warnings.isEmpty())
        val moved=OpeningEdits.remove(p,0)
        val stale=DemandEngine.collect(listOf(SourceRoom(room.id,room.name,PlanCodec.encode(moved),room.calculations.map{SavedCalculation(room.id,room.name,it.kind,it.surface,it.payload)})))
        assertTrue(stale.demands.isEmpty())
        assertTrue(stale.warnings.any{it.issue==Issue.STALE})
    }
    @Test fun marketAndCatalogCurrencySurviveZipAndCopy()=file{f->
        val market=fi.vladi.renovateit.math.ProjectMarket("SE","SEK")
        val state=ShoppingState(market=market)
        val card=fi.vladi.renovateit.math.CatalogMaterial("swedish",fi.vladi.renovateit.math.CatalogKind.PAINT,"Paint",volume="10",rate="8",price="250",currency="SEK")
        val snapshot=data.copy(projects=listOf(data.projects.single().copy(shopping=ShoppingCodec.encode(state))),
            catalog=fi.vladi.renovateit.math.CatalogCodec.encode(listOf(card)))
        BackupArchive.write(snapshot,f.outputStream())
        val restored=BackupArchive.read(f)
        assertEquals(snapshot,restored)
        assertEquals(market,ShoppingCodec.decode(BackupRemap.copy(restored.projects.single()).shopping!!).market)
        assertEquals(card,fi.vladi.renovateit.math.CatalogCodec.decode(restored.catalog!!).single())
        assertEquals("0",card.priceIn("EUR"));assertEquals("250",card.priceIn("SEK"))
    }
    @Test fun importedPhotoSurvivesZip()=file{f->
        val jpeg=java.io.ByteArrayOutputStream().let{out->
            check(javax.imageio.ImageIO.write(java.awt.image.BufferedImage(64,64,java.awt.image.BufferedImage.TYPE_INT_RGB),"jpeg",out))
            java.util.Base64.getEncoder().encodeToString(out.toByteArray())
        }
        val card=fi.vladi.renovateit.math.CatalogMaterial("picture",fi.vladi.renovateit.math.CatalogKind.LAMINATE,"Imported laminate",width="195",length="1288",pack="9",photo=jpeg,sourceUrl="https://shop.example/laminate/123")
        val parquet=card.copy(id="parquet-photo",kind=fi.vladi.renovateit.math.CatalogKind.PARQUET,name="Ter Hürne",width="200",length="2390",pack="7",sourceUrl="https://www.hornbach.de/p/ter-huerne-parkett/5743349/")
        val paper=card.copy(id="paper-photo",kind=fi.vladi.renovateit.math.CatalogKind.WALLPAPER,name="Wallpaper",width="530",length="10050",pack="",repeat="640",offset="320",sourceUrl="https://shop.example/paper/123")
        val narvik=card.copy(
            id="narvik",name="Laminaatti Logoclic Mänty Narvik",brand="LOGOCLIC",
            barcode="4042456402379",width="192",length="1285",pack="",packAreaM2="2.22",thicknessMm="8",
            sourceUrl="https://www.bauhaus.fi/laminaatti-logoclic-manty-narvik"
        )
        val cards=listOf(card,parquet,paper,narvik)
        val snapshot=data.copy(catalog=fi.vladi.renovateit.math.CatalogCodec.encode(cards))
        BackupArchive.write(snapshot,f.outputStream())
        val restored=fi.vladi.renovateit.math.CatalogCodec.decode(requireNotNull(BackupArchive.read(f).catalog))
        assertEquals(cards,restored)
        val recovered=restored.single{it.id=="narvik"}
        assertEquals(5L,recovered.packsForArea(BigDecimal("9.00")))
        assertTrue(recovered.pack.isEmpty())
        val photoBytes=java.util.Base64.getDecoder().decode(recovered.photo)
        assertArrayEquals(java.util.Base64.getDecoder().decode(jpeg),photoBytes)
        val image=javax.imageio.ImageIO.read(photoBytes.inputStream())
        assertEquals(64,image.width)
        assertEquals(64,image.height)
        assertEquals(data.projects,BackupArchive.read(f).projects)
    }
    @Test fun catalogRoundTrip()=file{f->
        val v=fi.vladi.renovateit.math.CatalogMaterial("test",fi.vladi.renovateit.math.CatalogKind.TILE,"Tile","Maker","0123456789012",width="600",length="300",pack="8",price="20.50")
        val membrane=fi.vladi.renovateit.math.CatalogMaterial("wet-membrane",fi.vladi.renovateit.math.CatalogKind.WATERPROOFING,"Kiilto KeraPro","Kiilto",pack="15",rate="0.75",wetUnit="L",price="90")
        val tape=fi.vladi.renovateit.math.CatalogMaterial("wet-tape",fi.vladi.renovateit.math.CatalogKind.WATERPROOFING,"Kiilto Nurkkavahvikenauha","Kiilto",color="100 mm",pack="25",wetUnit="M",price="24")
        val floor=v.copy(id="floor-tile",tileUse=fi.vladi.renovateit.math.TileUse.FLOOR)
        val wall=v.copy(id="wall-tile",tileUse=fi.vladi.renovateit.math.TileUse.WALL)
        val imported=fi.vladi.renovateit.math.CatalogMaterial("imported-paint",fi.vladi.renovateit.math.CatalogKind.PAINT,"Remontti-Ässä","Tikkurila","6408070001615",volume="2.7",rate="",sourceUrl="https://www.bauhaus.fi/sisamaali-tikkurila-remontti-assa-2-7-l")
        val cards=listOf(v,floor,wall,membrane,tape,imported)
        val d=data.copy(catalog=fi.vladi.renovateit.math.CatalogCodec.encode(cards))
        BackupArchive.write(d,f.outputStream());val restored=BackupArchive.read(f);assertEquals(d,restored)
        assertEquals(cards,fi.vladi.renovateit.math.CatalogCodec.decode(requireNotNull(restored.catalog)))
    }
    @Test fun allSupportedLanguagesSurviveArchive()=file{f->
        for(tag in fi.vladi.renovateit.math.SupportedLanguages.tags){
            val original=data.copy(settings=data.settings.copy(language=tag))
            BackupArchive.write(original,f.outputStream())
            assertEquals(original,BackupArchive.read(f))
        }
    }
    @Test fun roundTrip()=file{f->BackupArchive.write(data,f.outputStream());assertEquals(data,BackupArchive.read(f))}
    @Test fun emptyProjects()=file{f->val d=data.copy(projects=emptyList());BackupArchive.write(d,f.outputStream());assertEquals(d,BackupArchive.read(f))}
    @Test fun emptyFileAndEmptyZipAreRejected()=file{f->
        rejected{BackupArchive.read(f)}
        ZipOutputStream(f.outputStream()).use{}
        rejected{BackupArchive.read(f)}
    }
    @Test fun interruptedImportRemovesPartialStagingFile()=file{source->
        BackupArchive.write(data,source.outputStream())
        val original=source.readBytes()
        file{staged->
            val interrupted=object:FilterInputStream(source.inputStream()){
                var started=false
                override fun read(b:ByteArray,off:Int,len:Int):Int{
                    if(started)throw InterruptedIOException("Document provider disconnected")
                    started=true
                    return super.read(b,off,minOf(16,len))
                }
            }
            interrupted.use{input->
                try{
                    BackupArchive.stage(input,staged)
                    fail("Incomplete document was staged")
                }catch(_:InterruptedIOException){}
            }
            assertFalse(staged.exists())
        }
        assertArrayEquals(original,source.readBytes())
        assertEquals(data,BackupArchive.read(source))
    }
    @Test fun truncation()=file{f->BackupArchive.write(data,f.outputStream());val b=f.readBytes();f.writeBytes(b.copyOf(b.size-30));rejected{BackupArchive.read(f)}}
    @Test fun corruption()=file{f->BackupArchive.write(data,f.outputStream());val b=f.readBytes();b[b.size/3]=(b[b.size/3].toInt() xor 1).toByte();f.writeBytes(b);rejected{BackupArchive.read(f)}}
    @Test fun zipSlip()=file{f->ZipOutputStream(f.outputStream()).use{z->z.putNextEntry(ZipEntry("../projects.bin"));z.write(byteArrayOf(1));z.closeEntry()};rejected{BackupArchive.read(f)}}
    @Test fun compressedRejected()=file{f->ZipOutputStream(f.outputStream()).use{z->for(n in listOf("manifest.txt","projects.bin")){z.putNextEntry(ZipEntry(n));z.write(ByteArray(100000));z.closeEntry()}};rejected{BackupArchive.read(f)}}
    @Test fun badPayload()=file{f->val p=data.projects.single();val r=p.rooms.single();rejected{BackupArchive.write(data.copy(projects=listOf(p.copy(rooms=listOf(r.copy(calculations=listOf(tile.copy(payload="bad"))))))),f.outputStream())}}
    @Test fun duplicateIds()=file{f->rejected{BackupArchive.write(data.copy(projects=data.projects+data.projects),f.outputStream())}}
    @Test fun oversizedInput()=file{f->val stream=object:InputStream(){var remaining=BackupArchive.MAX_BYTES+65537;override fun read():Int=if(remaining-- >0)0 else -1;override fun read(b:ByteArray,off:Int,len:Int):Int{if(remaining<=0)return -1;val n=minOf(remaining,len);remaining-=n;return n}}
        rejected{BackupArchive.stage(stream,f)};assertFalse(f.exists())}
    @Test fun remapPreservesShoppingInventoryAndMarks(){
        val p=data.projects.single()
        fun src(v:BackupProject)=DemandEngine.collect(v.rooms.map{r->SourceRoom(r.id,r.name,r.plan,r.calculations.map{SavedCalculation(r.id,r.name,it.kind,it.surface,it.payload)})})
        val source=src(p);val d=source.demands.single()
        val state=ShoppingState(edits=mapOf(d.id to ItemEdit("Tile","SKU")))
        val row=ShoppingEngine.calculate(source,state).rows.single()
        val withStock=state.copy(rows=mapOf(row.id to RowEdit(BigDecimal.TEN,true)))
        val copy=BackupRemap.copy(p.copy(shopping=ShoppingCodec.encode(withStock)))
        assertNotEquals(p.id,copy.id);assertNotEquals(p.rooms.single().id,copy.rooms.single().id)
        val restored=ShoppingEngine.calculate(src(copy),ShoppingCodec.decode(copy.shopping!!)).rows.single()
        assertEquals("SKU",restored.sku);assertEquals(BigDecimal.TEN,restored.inventory);assertTrue(restored.acquired)
        assertEquals(p.rooms.single().history,copy.rooms.single().history)
    }
    @Test fun trailingBytesRejected()=file{f->BackupArchive.write(data,f.outputStream());f.appendBytes(byteArrayOf(1,2,3));rejected{BackupArchive.read(f)}}
    @Test fun wrongDigestWithValidZipCrc()=file{f->
        BackupArchive.write(data,f.outputStream())
        val entries=ZipFile(f).use{z->z.entries().toList().map{it.name to z.getInputStream(it).use{v->v.readBytes()}}}
        ZipOutputStream(f.outputStream()).use{z->for((n,raw)in entries){
            val bytes=raw.copyOf();if(n=="projects.bin")bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
            val e=ZipEntry(n);e.method=ZipEntry.STORED;e.size=bytes.size.toLong();e.compressedSize=e.size;e.crc=CRC32().apply{update(bytes)}.value
            z.putNextEntry(e);z.write(bytes);z.closeEntry()
        }}
        rejected{BackupArchive.read(f)}
    }
    @Test fun allModulesAndStaleHistoryRoundTrip()=file{f->
        val zero=BigDecimal.ZERO;val ten=BigDecimal.TEN
        val floor=FloorSpec(1_000_000,200_000,0,0,0,0,0,0,5,zero,ten)
        val paper=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,zero,ten,zero,zero,zero)
        val paint=Coating("White",0xffffff,ProductKind.PAINT,listOf(0),2,ten,RateUnit.M2_PER_L,zero,listOf(Can(1000,ten)),Goal.COST)
        val calculations=listOf(tile,
            BackupCalculation("flooring",-1,FloorSavedCodec.encode(SavedFloor(floor,FloorSavedCodec.fingerprint(plan)))),
            BackupCalculation("wallpaper",-1,PaperSavedCodec.encode(SavedPaper(paper,listOf(0),PaperSavedCodec.fingerprint(plan)))),
            BackupCalculation("painting",-1,PaintSavedCodec.encode(SavedPaint(listOf(paint,paint.copy(kind=ProductKind.PRIMER)),false,PaintSavedCodec.fingerprint(plan)))))
        val p=data.projects.single();val r=p.rooms.single().copy(calculations=calculations,history=calculations.map{BackupHistory(it,5)})
        val full=data.copy(projects=listOf(p.copy(rooms=listOf(r),shopping=ShoppingCodec.encode(ShoppingState(extras=listOf(Extra("x","Brush",2,ten,true))))),
            BackupProject("p2","Empty",4,5,false,emptyList(),null)))
        BackupArchive.write(full,f.outputStream());val restored=BackupArchive.read(f);assertEquals(full,restored)
        val copied=BackupRemap.copy(restored.projects.first())
        assertEquals(calculations,copied.rooms.single().calculations);assertEquals(r.history,copied.rooms.single().history)
        assertEquals(full.projects.first().shopping,copied.shopping)
    }
    @Test fun excessiveDecimalExponentRejected(){
        val p=data.projects.single()
        val r=p.rooms.single()
        val fields=tile.payload.split('|').toMutableList()
        fields[9]="1E+1000000000"
        val invalid=tile.copy(payload=fields.joinToString("|"))
        rejected{BackupArchive.validate(data.copy(projects=listOf(p.copy(rooms=listOf(r.copy(calculations=listOf(invalid)))))))}
    }
    @Test fun excessiveShoppingPriceExponentRejected(){
        val p=data.projects.single()
        // Encode directly to avoid expanding the malicious decimal during test setup.
        val raw="1\nE|eA|QnJ1c2g|1|1E+1000000000|false"
        rejected{BackupArchive.validate(data.copy(projects=listOf(p.copy(shopping=raw))))}
    }
    @Test fun manufacturerShadeSurvivesArchiveAndRemap()=file{f->
        val shade=PaintPalette.search("Teknos","T1758").single().shade
        val paint=Coating("Interior paint",shade.rgb,ProductKind.PAINT,listOf(0),2,BigDecimal.TEN,RateUnit.M2_PER_L,
            BigDecimal.ZERO,listOf(Can(1000,BigDecimal.TEN)),Goal.COST,shade)
        val payload=PaintSavedCodec.encode(SavedPaint(listOf(paint),false,PaintSavedCodec.fingerprint(plan)))
        val p=data.projects.single()
        val r=p.rooms.single().copy(calculations=listOf(BackupCalculation("painting",-1,payload)))
        val full=data.copy(projects=listOf(p.copy(rooms=listOf(r),shopping=null)))
        BackupArchive.write(full,f.outputStream())
        val restored=BackupRemap.copy(BackupArchive.read(f).projects.single())
        assertEquals(shade,PaintSavedCodec.decode(restored.rooms.single().calculations.single().payload).coatings.single().shade)
    }
    @Test fun groutAndSiliconeSurviveBackupAndRemap()=file{f->
        val choice=GroutCatalogue.choice("Weber rapid grout","35 Khaki")
        val payload=TileSavedCodec.encode(TileSavedCodec.decode(tile.payload).copy(grout=choice))
        val p=data.projects.single()
        val r=p.rooms.single().copy(calculations=listOf(tile.copy(payload=payload)))
        val full=data.copy(projects=listOf(p.copy(rooms=listOf(r),shopping=null)))
        BackupArchive.write(full,f.outputStream())
        val restored=BackupRemap.copy(BackupArchive.read(f).projects.single())
        assertEquals(choice,TileSavedCodec.decode(restored.rooms.single().calculations.single().payload).grout)
    }
    @Test fun wetMaterialPlanSurvivesZip(){
        val g=GroutCatalogue.choice("Kiilto","40 Concrete")
        val wet=WetPlan("Kiilto",g,WetCatalogue.products("Kiilto",g).map{v->
            WetLine(v.role,v.suggestedRate?:if(v.areaRate)BigDecimal.ONE else BigDecimal.ZERO,
                v.sizes.firstOrNull()?:BigDecimal.ONE,BigDecimal.TEN)
        },BigDecimal("5"),BigDecimal("5"))
        file{f->
            val payload=TileSavedCodec.encode(TileSavedCodec.decode(tile.payload).copy(grout=g,wet=wet))
            val p=data.projects.single()
            val r=p.rooms.single().copy(calculations=listOf(tile.copy(payload=payload)))
            BackupArchive.write(data.copy(projects=listOf(p.copy(rooms=listOf(r),shopping=null))),f.outputStream())
            val restored=BackupRemap.copy(BackupArchive.read(f).projects.single())
            assertEquals(wet,TileSavedCodec.decode(restored.rooms.single().calculations.single().payload).wet)
        }
    }
    @Test fun bathroomTypeAndWaterproofingSurviveZipAndCopy()=file{f->
        val card=WetPersonalCatalog.templates().first{it.brand=="Kiilto"&&it.name=="Kiilto KeraPro"&&it.pack=="15"}.copy(id="saved-membrane",price="90")
        val v=WaterproofPlan("Kiilto",listOf(-1),WaterproofEngine.products("Kiilto").map{p->
            val variant=if(p.role==WetRole.TAPE)"100 mm" else ""
            val line=WetLine(p.role,p.suggestedRate?:if(p.areaRate)BigDecimal("0.1")else BigDecimal.ZERO,
                WetAudit.waterproofPacks("Kiilto",p,variant).firstOrNull()?:BigDecimal.ONE,BigDecimal.ZERO,variant)
            if(p.role==WetRole.MEMBRANE)WetPersonalCatalog.apply(card,"Kiilto",p,line)else line
        },BigDecimal.ZERO,TileSavedCodec.fingerprint(plan))
        val records=listOf(BackupCalculation("room_type",-1,"BATHROOM"),BackupCalculation("waterproofing",-1,WaterproofCodec.encode(v)))
        val p=data.projects.single()
        val full=data.copy(projects=listOf(p.copy(rooms=listOf(p.rooms.single().copy(calculations=records,history=emptyList())),shopping=null)),catalog=fi.vladi.renovateit.math.CatalogCodec.encode(listOf(card)))
        BackupArchive.write(full,f.outputStream())
        val restored=BackupArchive.read(f);assertEquals(full,restored)
        assertEquals(listOf(card),fi.vladi.renovateit.math.CatalogCodec.decode(requireNotNull(restored.catalog)))
        val copied=BackupRemap.copy(restored.projects.single()).rooms.single().calculations
        assertEquals(records,copied)
        val needs=WaterproofEngine.calculate(plan,WaterproofCodec.decode(copied.single{it.kind=="waterproofing"}.payload))
        val membrane=needs.single{it.product.role==WetRole.MEMBRANE}
        assertEquals(0,BigDecimal("15").compareTo(membrane.pack));assertEquals(0,BigDecimal("90").compareTo(membrane.price))
    }
}
