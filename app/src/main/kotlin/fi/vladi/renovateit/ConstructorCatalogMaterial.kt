package fi.vladi.renovateit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.CatalogIdentity

/** A calculation keeps a stable identity; a thumbnail is looked up locally by
 * that identity, never by title or remote URL and never duplicated in a plan. */
@Composable
internal fun ConstructorCatalogMaterial(identity: CatalogIdentity) {
    val application = LocalContext.current.applicationContext as RenovateApplication
    val settings = remember(application) { application.settings }
    val materials by settings.materials.collectAsState(initial=emptyList())
    val photo = materials.firstOrNull { it.id == identity.id }?.photo.orEmpty()
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        if(photo.isNotEmpty()) CatalogPhoto(photo)
        Text(identity.name,style=MaterialTheme.typography.bodySmall)
    }
}
