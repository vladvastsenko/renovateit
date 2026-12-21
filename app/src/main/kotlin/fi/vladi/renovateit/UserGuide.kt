package fi.vladi.renovateit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
@Composable internal fun UserGuide(language: String){
    val sections=listOf(R.string.catalog_title to R.string.catalog_note,R.string.catalog_manufacturers to R.string.catalog_brand_note,R.string.projects to R.string.guide_projects,R.string.room_editor to R.string.guide_geometry,R.string.recalculate_materials to R.string.guide_opening_refresh,R.string.tiles to R.string.guide_tiles,R.string.flooring to R.string.guide_floor,R.string.wallpaper to R.string.guide_paper,R.string.paint to R.string.guide_paint,R.string.shopping to R.string.guide_shopping,R.string.backup_title to R.string.guide_backup)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=12.dp)){
        item { FullGuideLink(language) }
        items(sections.size){i->val (title,body)=sections[i];Text("${i+1}. "+stringResource(title),style=MaterialTheme.typography.titleMedium);Text(stringResource(body));HorizontalDivider()}
    }
}
