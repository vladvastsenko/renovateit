package fi.vladi.renovateit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.settings.SettingsRepository
import fi.vladi.renovateit.wallpaper.Match
import fi.vladi.renovateit.wallpaper.PaperSpec
import fi.vladi.renovateit.wallpaper.WallpaperEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
class StoreToConstructorTest {
    @Test fun publicProductSnapshotSurvivesCatalogueSaveAndSuppliesWallpaperGeometry() = runBlocking {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val url="https://www.bauhof.ee/et/p/705988/tapeet-as-creation-four-seasons-35899-1-0-53x10-05m"
        val title="TAPEET AS CREATION FOUR SEASONS 35899-1 0,53X10,05M"
        val html="""
            <h1>$title</h1>
            <script type="application/ld+json">{"@type":"Product","name":"$title","sku":"705988","gtin13":"4051315350843"}</script>
            <table><tr><th>Mustrisamm, cm</th><td>18.00</td></tr>
            <tr><th>Mustripaigutus</th><td>Otse paigutus</td></tr>
            <tr><th>Paani laius</th><td>53 cm</td></tr>
            <tr><th>Rulli pikkus, cm</th><td>1005.00</td></tr></table>
        """.trimIndent()
        val bitmap=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        val photo=try{
            val out=ByteArrayOutputStream();check(bitmap.compress(Bitmap.CompressFormat.JPEG,75,out))
            Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)
        }finally{bitmap.recycle()}
        // The selected photo is a local stand-in for the WebView payload; no live request here.
        val page=SelectedStorePage(url,title,html,photo)
        val reviewed=selectedProduct(page,CatalogKind.WALLPAPER,"","EUR",allowRefetch=false).copy(photo=page.photo)
        val repo=SettingsRepository(ctx)
        try{
            repo.saveMaterial(reviewed)
            val actual=SettingsRepository(ctx).catalogSnapshot().single{it.id==reviewed.id}
            assertEquals(reviewed,actual)
            assertEquals(listOf("530","10050","180","0"),listOf(actual.width,actual.length,actual.repeat,actual.offset))
            assertTrue(actual.readyForCalculation)
            val decoded=Base64.decode(actual.photo,Base64.DEFAULT)
            requireNotNull(BitmapFactory.decodeByteArray(decoded,0,decoded.size)).recycle()
            val z=BigDecimal.ZERO
            val spec=PaperSpec(actual.width.toLong(),actual.length.toLong(),actual.repeat.toLong(),
                actual.offset.toLong(),Match.STRAIGHT,false,0,0,0,0,0,z,z,z,z,z)
            val result=WallpaperEngine.calculate(RoomPlan.rectangle(3000,3500,2500),spec,listOf(0))
            assertTrue(result.newRolls>0)
            assertEquals(180L,result.spec.repeat)
        }finally{repo.deleteMaterial(reviewed.id)}
    }
}
