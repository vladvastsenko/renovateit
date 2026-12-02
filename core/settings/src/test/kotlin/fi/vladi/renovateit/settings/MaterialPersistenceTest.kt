package fi.vladi.renovateit.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import fi.vladi.renovateit.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MaterialPersistenceTest {
    @Test fun savesAllMaterialsAcrossReopen()=runBlocking{
        val dir=kotlin.io.path.createTempDirectory("renovateit-materials").toFile()
        val file=File(dir,"materials.preferences_pb")
        var scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
        try{
            fun repo()=SettingsRepository(PreferenceDataStoreFactory.create(scope=scope){file})
            val first=repo()
            val jpeg=java.io.ByteArrayOutputStream().let{out->
            check(javax.imageio.ImageIO.write(java.awt.image.BufferedImage(64,64,java.awt.image.BufferedImage.TYPE_INT_RGB),"jpeg",out))
            java.util.Base64.getEncoder().encodeToString(out.toByteArray())
        }
            val cards=(1..8).map{CatalogMaterial("tile-$it",CatalogKind.TILE,"Tile $it",width="200",length="400",pack="8",tileUse=if(it%2==0)TileUse.FLOOR else TileUse.WALL)}+
                (1..7).map{CatalogMaterial("paper-$it",CatalogKind.WALLPAPER,"Paper $it",width="530",length="10050")}+
                (1..4).map{CatalogMaterial("paint-$it",CatalogKind.PAINT,"Paint $it",volume="9",rate="10")}+
                CatalogMaterial("wet-1",CatalogKind.WATERPROOFING,"Kiilto KeraPro","Kiilto",pack="5",rate="0.75",wetUnit="L",price="44.9")+
                CatalogMaterial("wet-2",CatalogKind.WATERPROOFING,"ARDEX 8","ARDEX",pack="20",rate="0.75",wetUnit="KG")+
                CatalogMaterial("import-parquet",CatalogKind.PARQUET,"Imported parquet",width="200",length="2390",pack="7",photo=jpeg,sourceUrl="https://shop.example/parquet/123")+
                CatalogMaterial("import-paper",CatalogKind.WALLPAPER,"Imported wallpaper",width="530",length="10050",repeat="640",offset="320",photo=jpeg,sourceUrl="https://shop.example/paper/123")+
                CatalogMaterial("draft",CatalogKind.TILE,"Imported without package",width="600",length="600",pack="",photo=jpeg,sourceUrl="https://shop.example/tile/123")
            for(v in cards)first.saveMaterial(v)
            first.chooseLanguage("ru")
            first.setStoreCountry("EE")
            first.setPreferredName("  Алекс  ")
            assertEquals("Алекс",first.settings.first().preferredName)
            first.chooseLanguage("fi")
            assertEquals("EE",first.settings.first().storeCountry)
            assertEquals("fi",first.settings.first().language)
            assertEquals(cards,first.catalogSnapshot())
            scope.coroutineContext[Job]!!.cancelAndJoin()
            scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
            val second=repo()
            assertEquals("EE",second.settings.first().storeCountry)
            assertEquals("Алекс",second.settings.first().preferredName)
            second.restore(UserSettings(language="ru"),restoreCountry=false,restoreName=false)
            assertEquals("Алекс",second.settings.first().preferredName)
            assertEquals("EE",second.settings.first().storeCountry)
            second.restore(UserSettings(language="ru",storeCountry="DE"))
            assertEquals("DE",second.settings.first().storeCountry)
            assertEquals("",second.settings.first().preferredName)
            second.setPreferredName("Anne-Marie")
            second.setPreferredName("")
            assertEquals("",second.settings.first().preferredName)
            assertEquals(cards,second.catalogSnapshot())
            val completed=cards.last().copy(pack="4")
            second.saveMaterial(completed)
            assertEquals(cards.dropLast(1)+completed,second.catalogSnapshot())
            assertEquals(jpeg,second.catalogSnapshot().last().photo)
            second.deleteMaterial("tile-1")
            assertEquals(cards.size-1,second.catalogSnapshot().size)
        }finally{scope.coroutineContext[Job]!!.cancelAndJoin();dir.deleteRecursively()}
    }
}
