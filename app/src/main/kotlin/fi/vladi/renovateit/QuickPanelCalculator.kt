package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

private data class QuickPanelRequest(val plan: RoomPlan, val spec: PanelSpec)

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun QuickPanelCalculator(units: UnitSystem) {
    var wallWidth by rememberSaveable(units) { mutableStateOf("") }
    var wallHeight by rememberSaveable(units) { mutableStateOf("") }
    var boardWidth by rememberSaveable(units) { mutableStateOf(roomLengthText(85_000, units)) }
    var boardLength by rememberSaveable(units) { mutableStateOf(roomLengthText(2_400_000, units)) }
    var reserve by rememberSaveable { mutableStateOf("10") }
    var direction by rememberSaveable { mutableStateOf(PanelDirection.VERTICAL) }
    var catalogOpen by rememberSaveable { mutableStateOf(false) }
    var boardName by rememberSaveable { mutableStateOf("") }
    val request = remember(wallWidth, wallHeight, boardWidth, boardLength, reserve, direction, units) {
        runCatching {
            QuickPanelRequest(
                RoomPlan.rectangle(roomLength(wallWidth, units), 1_000_000, roomLength(wallHeight, units)),
                PanelSpec(roomLength(boardWidth, units), roomLength(boardLength, units), direction, reserve.toInt())
            )
        }.getOrNull()
    }
    var result by remember(request) { mutableStateOf<PanelResult?>(null) }
    var failed by remember(request) { mutableStateOf(false) }
    LaunchedEffect(request) {
        if (request != null) try {
            result = runInterruptible(Dispatchers.Default) {
                PanelEngine.layout(request.plan, request.spec, listOf(0))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }

    Column(
        Modifier.fillMaxSize().testTag("quickPanelCalculator").verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.panel_quick_note), style=MaterialTheme.typography.bodyMedium)
        DimensionField(wallWidth, { wallWidth=it }, R.string.panel_wall_width, units, 3000,
            modifier=Modifier.fillMaxWidth().testTag("quickPanelWallWidth"), roomDimension=true)
        DimensionField(wallHeight, { wallHeight=it }, R.string.wall_height, units, 2400,
            modifier=Modifier.fillMaxWidth().testTag("quickPanelWallHeight"), roomDimension=true)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=direction==PanelDirection.VERTICAL, onClick={ direction=PanelDirection.VERTICAL },
                label={ Text(stringResource(R.string.panel_vertical)) })
            FilterChip(selected=direction==PanelDirection.HORIZONTAL, onClick={ direction=PanelDirection.HORIZONTAL },
                label={ Text(stringResource(R.string.panel_horizontal)) })
        }
        OutlinedButton(onClick={ catalogOpen=true }, modifier=Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.catalog_choose))
        }
        if (boardName.isNotBlank()) Text(boardName, style=MaterialTheme.typography.bodySmall)
        DimensionField(boardWidth, { boardWidth=it; boardName="" }, R.string.panel_coverage, units, 85,
            modifier=Modifier.fillMaxWidth().testTag("quickPanelBoardWidth"), roomDimension=true)
        DimensionField(boardLength, { boardLength=it; boardName="" }, R.string.panel_stock_length, units, 2400,
            modifier=Modifier.fillMaxWidth().testTag("quickPanelBoardLength"), roomDimension=true)
        OutlinedTextField(reserve, { reserve=it }, label={ Text(stringResource(R.string.panel_reserve)) },
            modifier=Modifier.fillMaxWidth().testTag("quickPanelReserve"), singleLine=true,
            isError=reserve.toIntOrNull()?.let { it !in 0..100 }!=false,
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        val computed = result
        when {
            failed -> Text(stringResource(R.string.operation_failed), color=MaterialTheme.colorScheme.error)
            computed != null -> {
                computed.faces.singleOrNull()?.let { PanelPreview(it) }
                val format=rememberPanelNumberFormat()
                val metric=units==UnitSystem.METRIC
                val area=format.format(computed.netAreaM2*(if(metric)1.0 else 10.7639104167))
                val cut=format.format(computed.cutMetres*(if(metric)1.0 else 3.280839895))
                Text(stringResource(R.string.panel_net_area)+": "+area+(if(metric)" m²" else " ft²"),
                    modifier=Modifier.testTag("quickPanelArea"))
                Text(stringResource(R.string.panel_cut_length)+": "+cut+(if(metric)" m" else " ft"))
                Text(stringResource(R.string.panel_stock)+": "+computed.stockBoards)
                Text(stringResource(R.string.panel_purchase)+": "+computed.purchaseBoards,
                    modifier=Modifier.testTag("quickPanelPurchase"), style=MaterialTheme.typography.titleMedium)
            }
            request != null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            listOf(wallWidth, wallHeight, boardWidth, boardLength, reserve).none { it.isBlank() } ->
                Text(stringResource(R.string.invalid_plan), color=MaterialTheme.colorScheme.error)
        }
        Text(stringResource(R.string.panel_conservative), style=MaterialTheme.typography.bodySmall)
    }
    if (catalogOpen) PanelCatalogDialog(close={ catalogOpen=false }) { name, width, length ->
        boardWidth=roomLengthText(width, units)
        boardLength=roomLengthText(length, units)
        boardName=name
        catalogOpen=false
    }
}
