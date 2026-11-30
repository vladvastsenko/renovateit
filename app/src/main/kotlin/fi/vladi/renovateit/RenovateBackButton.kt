package fi.vladi.renovateit

import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Shared accessible icon button. The localized description remains available to TalkBack. */
@Composable internal fun RenovateBackButton(onClick:()->Unit,enabled:Boolean=true,modifier:Modifier=Modifier){
    FilledTonalIconButton(onClick=onClick,enabled=enabled,modifier=modifier.size(48.dp)){
        Icon(painterResource(R.drawable.ic_renovate_back),contentDescription=stringResource(R.string.back),modifier=Modifier.size(24.dp))
    }
}
