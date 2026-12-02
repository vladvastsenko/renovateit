package fi.vladi.renovateit

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.math.RoomLengthInput
import fi.vladi.renovateit.settings.UnitSystem
import fi.vladi.renovateit.geometry.MAX_COORD
import java.math.BigDecimal
import java.math.RoundingMode

internal fun roomLength(value:String,units:UnitSystem)=RoomLengthInput.parse(value,units==UnitSystem.METRIC)
internal fun roomLengthText(value:Long,units:UnitSystem)=RoomLengthInput.format(value,units==UnitSystem.METRIC)
internal fun roomLengthUnit(units:UnitSystem)=RoomLengthInput.unit(units==UnitSystem.METRIC)
internal fun roomLengthFactor(units:UnitSystem)=RoomLengthInput.factor(units==UnitSystem.METRIC)

internal fun dimensionExample(mm:Long,units:UnitSystem,roomDimension:Boolean=false):String =
    if(roomDimension)roomLengthText(mm*1000L,units) else if(units==UnitSystem.METRIC)mm.toString() else BigDecimal.valueOf(mm).divide(BigDecimal("25.4"),3,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

internal fun dimensionValid(value:String,units:UnitSystem,allowZero:Boolean=false,allowNegative:Boolean=false,roomDimension:Boolean=false):Boolean =
    value.isNotBlank()&&runCatching{
        val n=DecimalInput.parse(value).multiply(BigDecimal.valueOf(if(roomDimension)roomLengthFactor(units)else if(units==UnitSystem.METRIC)1000L else 25400L)).setScale(0,RoundingMode.HALF_UP)
        n>=BigDecimal.valueOf(if(allowNegative)-MAX_COORD else if(allowZero)0L else 1L)&&n<=BigDecimal.valueOf(MAX_COORD)
    }.getOrDefault(false)

/** Placeholder is presentation only: it is never passed to a calculation. */
@Composable internal fun DimensionField(value:String,change:(String)->Unit,label:Int,units:UnitSystem,
    exampleMm:Long,enabled:Boolean=true,allowZero:Boolean=false,allowNegative:Boolean=false,modifier:Modifier=Modifier.fillMaxWidth(),roomDimension:Boolean=false){
    val title=stringResource(label)
    val invalid=value.isNotBlank()&&!dimensionValid(value,units,allowZero,allowNegative,roomDimension)
    val help: (@Composable ()->Unit)?=when{
        value.isBlank()->({Text(stringResource(R.string.dimension_enter,title))})
        invalid->({Text(stringResource(R.string.dimension_invalid))})
        else->null
    }
    OutlinedTextField(value,change,modifier=modifier,enabled=enabled,singleLine=true,
        label={Text(title+" ("+(if(roomDimension)roomLengthUnit(units)else if(units==UnitSystem.METRIC)"mm" else "in")+")")},
        placeholder={Text(dimensionExample(exampleMm,units,roomDimension),color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.45f))},
        supportingText=help,
        isError=invalid,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
}
