package fi.vladi.renovateit
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

@Composable internal fun compactWindow():Boolean {
    val height=LocalWindowInfo.current.containerSize.height
    return with(LocalDensity.current){height.toDp()<500.dp}
}
/** A single horizontally scrollable action row on short windows keeps the drawing visible. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun LayoutActions(content:@Composable ()->Unit){
    if(compactWindow()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){content()}
    else FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){content()}
}
