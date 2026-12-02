package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem

@Composable internal fun RoomShapeDimensions(shape:Int,units:UnitSystem,close:()->Unit,accept:(RoomPlan)->Unit){
    var w by rememberSaveable{mutableStateOf("")}
    var d by rememberSaveable{mutableStateOf("")}
    var h by rememberSaveable{mutableStateOf("")}
    var x by rememberSaveable{mutableStateOf("")}
    var y by rememberSaveable{mutableStateOf("")}
    val ready=listOf(w,d,h).all{dimensionValid(it,units,roomDimension=true)}&&(shape==1||listOf(x,y).all{dimensionValid(it,units,roomDimension=true)})
    val preview=remember(w,d,h,x,y,shape,units){
        if(!ready)null else runCatching{
            fun n(s:String)=roomLength(s,units)
            val plan=when(shape){
                1->RoomPlan.rectangle(n(w),n(d),n(h))
                2->RoomPlan.lShape(n(w),n(d),n(h),n(x),n(y))
                else->RoomPlan.uShape(n(w),n(d),n(h),n(x),n(y))
            }
            RoomGeometry.metrics(plan);plan
        }.getOrNull()
    }
    AlertDialog(onDismissRequest=close,title={Text(stringResource(when(shape){1->R.string.rectangle;2->R.string.l_shape;else->R.string.u_shape}))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            DimensionField(w,{w=it},R.string.room_dimension_width,units,4000,roomDimension=true)
            DimensionField(d,{d=it},R.string.paint_depth,units,3000,roomDimension=true)
            DimensionField(h,{h=it},R.string.wall_height,units,2500,roomDimension=true)
            if(shape!=1){
                DimensionField(x,{x=it},if(shape==2)R.string.dimension_cut_width else R.string.dimension_arm_width,units,1000,roomDimension=true)
                DimensionField(y,{y=it},R.string.dimension_cut_depth,units,1000,roomDimension=true)
            }
            if(ready&&preview==null)Text(stringResource(R.string.dimension_invalid),color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(enabled=preview!=null,onClick={preview?.let(accept)}){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
