package fi.vladi.renovateit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import androidx.compose.ui.platform.LocalConfiguration

private fun factor(units: UnitSystem) = if (units == UnitSystem.METRIC) 1000L else 25400L
private fun readLength(value: String, units: UnitSystem): Long =
    BigDecimal(value.replace(',', '.')).multiply(BigDecimal.valueOf(factor(units))).setScale(0, RoundingMode.HALF_UP).longValueExact()
private fun writeLength(value: Long, units: UnitSystem): String =
    BigDecimal.valueOf(value).divide(BigDecimal.valueOf(factor(units)), 7, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun RoomEditor(repository: ProjectRepository, roomId: String, name: String, units: UnitSystem, onBusy: (Boolean) -> Unit) {
    var plan by remember(roomId) { mutableStateOf<RoomPlan?>(null) }
    var loaded by remember(roomId) { mutableStateOf(false) }
    var failed by remember(roomId) { mutableStateOf(false) }
    var busy by remember(roomId) { mutableStateOf(false) }
    var invalid by remember(roomId) { mutableStateOf(false) }
    var history by remember(roomId) { mutableStateOf(listOf<RoomPlan>()) }
    var future by remember(roomId) { mutableStateOf(listOf<RoomPlan>()) }
    val scope = rememberCoroutineScope()
    var edit by rememberSaveable(roomId) { mutableStateOf(false) }
    var vertices by rememberSaveable(roomId) { mutableStateOf("") }
    var height by rememberSaveable(roomId) { mutableStateOf("") }
    var obstacles by rememberSaveable(roomId) { mutableStateOf("") }
    var openings by rememberSaveable(roomId) { mutableStateOf("") }
    LaunchedEffect(roomId) {
        try { plan = repository.loadPlan(roomId); loaded = true }
        catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    DisposableEffect(roomId) { onDispose { onBusy(false) } }
    fun persist(next: RoomPlan, action: Int = 0) {
        if (busy) return
        try { RoomGeometry.metrics(next) } catch (_: Exception) { invalid = true; return }
        busy = true; onBusy(true); invalid = false; failed = false
        scope.launch {
            try {
                repository.savePlan(roomId, next)
                val old = plan
                when (action) {
                    -1 -> { history = history.dropLast(1); if(old != null) future = (future + old).takeLast(50) }
                    1 -> { future = future.dropLast(1); if(old != null) history = (history + old).takeLast(50) }
                    else -> { if(old != null) history = (history + old).takeLast(50); future = emptyList() }
                }
                plan = next; edit = false
            } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
            finally { busy = false; onBusy(false) }
        }
    }
    fun editPlan(p: RoomPlan) {
        fun f(n: Long) = writeLength(n,units)
        vertices = p.vertices.joinToString("\n") { "${f(it.x)} ${f(it.y)}" }
        height = f(p.wallHeight)
        obstacles = p.obstacles.joinToString("\n") { "${f(it.x)} ${f(it.y)} ${f(it.width)} ${f(it.depth)}" }
        openings = p.openings.joinToString("\n") { "${it.edge+1} ${f(it.offset)} ${f(it.width)} ${f(it.sill)} ${f(it.height)} ${it.kind.name}" }
        invalid = false; edit = true
    }
    fun parse(): RoomPlan {
        fun lines(s: String) = s.lineSequence().filter { it.isNotBlank() }.map { it.trim().split(Regex("\\s+")) }.toList()
        fun n(s: String) = readLength(s,units)
        return RoomPlan(lines(vertices).map { require(it.size==2); Point(n(it[0]),n(it[1])) },n(height),
            lines(obstacles).map { require(it.size==4); Obstacle(n(it[0]),n(it[1]),n(it[2]),n(it[3])) },
            lines(openings).map { require(it.size==6); Opening(it[0].toInt()-1,n(it[1]),n(it[2]),n(it[3]),n(it[4]),OpeningKind.valueOf(it[5].uppercase(java.util.Locale.ROOT))) })
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text(name, style = MaterialTheme.typography.titleLarge)
        if(failed) Text(stringResource(R.string.operation_failed), color=MaterialTheme.colorScheme.error)
        if(!loaded) { if(!failed) CircularProgressIndicator(); return@Column }
        val current = plan
        if(current != null) {
            val metrics = remember(current) { RoomGeometry.metrics(current) }
            val locale = LocalConfiguration.current.locales[0]
            val nf = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 } }
            val imperial = units == UnitSystem.IMPERIAL
            val areaFactor = if(imperial) 10.7639104167 else 1.0
            val areaUnit = if(imperial) "ft²" else "m²"
            Text(stringResource(R.string.floor_area) + ": " + nf.format(metrics.netFloorM2*areaFactor) + " " + areaUnit)
            Text(stringResource(R.string.wall_area) + ": " + nf.format(metrics.netWallM2*areaFactor) + " " + areaUnit)
            Text(stringResource(R.string.perimeter) + ": " + nf.format(metrics.perimeterM*(if(imperial) 3.280839895 else 1.0)) + if(imperial) " ft" else " m")
            PlanCanvas(current,Modifier.weight(1f).fillMaxWidth())
        } else { Box(Modifier.weight(1f)) { Text(stringResource(R.string.no_plan)) } }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            OutlinedButton(enabled=!busy,onClick={editPlan(RoomPlan.rectangle(4_000_000,3_000_000,2_500_000))}) { Text(stringResource(R.string.rectangle)) }
            OutlinedButton(enabled=!busy,onClick={editPlan(RoomPlan.lShape(4_000_000,3_000_000,2_500_000,1_000_000,1_000_000))}) { Text(stringResource(R.string.l_shape)) }
            OutlinedButton(enabled=!busy,onClick={editPlan(RoomPlan.uShape(4_000_000,3_000_000,2_500_000,1_000_000,1_000_000))}) { Text(stringResource(R.string.u_shape)) }
            Button(enabled=!busy,onClick={editPlan(current ?: RoomPlan.rectangle(4_000_000,3_000_000,2_500_000))}) { Text(stringResource(R.string.edit_plan)) }
            TextButton(enabled=!busy && history.isNotEmpty(),onClick={persist(history.last(),-1)}) { Text(stringResource(R.string.undo)) }
            TextButton(enabled=!busy && future.isNotEmpty(),onClick={persist(future.last(),1)}) { Text(stringResource(R.string.redo)) }
        }
    }
    if(edit) {
        AlertDialog(onDismissRequest={if(!busy) edit=false},title={Text(stringResource(R.string.edit_plan))},
            text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.plan_format,if(units==UnitSystem.METRIC) "mm" else "in"))
                    if(invalid) Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
                    if(failed) Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
                    OutlinedTextField(height,{height=it},label={Text(stringResource(R.string.wall_height))},singleLine=true,enabled=!busy)
                    OutlinedTextField(vertices,{vertices=it},label={Text(stringResource(R.string.vertices))},minLines=3,enabled=!busy)
                    OutlinedTextField(obstacles,{obstacles=it},label={Text(stringResource(R.string.obstacles))},minLines=2,enabled=!busy)
                    OutlinedTextField(openings,{openings=it},label={Text(stringResource(R.string.openings))},minLines=2,enabled=!busy)
                }
            },
            confirmButton={TextButton(enabled=!busy,onClick={
                try { persist(parse()) } catch (_: Exception) { invalid=true }
            }) { Text(stringResource(R.string.save)) }},
            dismissButton={TextButton(enabled=!busy,onClick={edit=false}) { Text(stringResource(R.string.cancel)) }})
    }
}
@Composable private fun PlanCanvas(plan: RoomPlan, modifier: Modifier) {
    var zoom by remember(plan) { mutableFloatStateOf(1f) }
    var pan by remember(plan) { mutableStateOf(Offset.Zero) }
    val outlineColor = MaterialTheme.colorScheme.primary
    val fillColor = MaterialTheme.colorScheme.primaryContainer
    val obstacleColor = MaterialTheme.colorScheme.tertiary
    val doorColor = MaterialTheme.colorScheme.error
    val windowColor = MaterialTheme.colorScheme.secondary
    Canvas(modifier.pointerInput(plan) {
        detectTransformGestures { centroid, delta, scale, _ ->
            val old=zoom
            zoom=(zoom*scale).coerceIn(0.5f,12f)
            val center=Offset(size.width/2f,size.height/2f)
            pan = (pan + center - centroid)*(zoom/old) + centroid - center + delta
        }
    }) {
        val minX=plan.vertices.minOf { it.x }; val maxX=plan.vertices.maxOf { it.x }
        val minY=plan.vertices.minOf { it.y }; val maxY=plan.vertices.maxOf { it.y }
        val cx=(minX+maxX)/2.0; val cy=(minY+maxY)/2.0
        val scale = minOf((size.width-32.dp.toPx()).coerceAtLeast(1f)/(maxX-minX).toFloat(),
            (size.height-32.dp.toPx()).coerceAtLeast(1f)/(maxY-minY).toFloat())*zoom
        fun p(x: Double,y: Double)=Offset((x-cx).toFloat()*scale+center.x+pan.x,(y-cy).toFloat()*scale+center.y+pan.y)
        fun path(points: List<Point>)=Path().apply {
            points.forEachIndexed { i,v -> val a=p(v.x.toDouble(),v.y.toDouble()); if(i==0) moveTo(a.x,a.y) else lineTo(a.x,a.y) }; close()
        }
        val boundary=path(plan.vertices)
        drawPath(boundary,fillColor)
        drawPath(boundary,outlineColor,style=Stroke(2.dp.toPx()))
        for(o in plan.obstacles) drawPath(path(o.vertices()),obstacleColor.copy(alpha=.65f))
        for(o in plan.openings) {
            val a=plan.vertices[o.edge]; val b=plan.vertices[(o.edge+1)%plan.vertices.size]; val len=RoomGeometry.edgeLength(plan,o.edge)
            fun along(t: Long)=p(a.x+(b.x-a.x)*t.toDouble()/len,a.y+(b.y-a.y)*t.toDouble()/len)
            drawLine(if(o.kind==OpeningKind.DOOR) doorColor else windowColor,along(o.offset),along(o.offset+o.width),5.dp.toPx())
        }
        for(v in plan.vertices) drawCircle(outlineColor,3.dp.toPx(),p(v.x.toDouble(),v.y.toDouble()))
    }
}
