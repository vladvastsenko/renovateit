package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.GreetingPeriod
import fi.vladi.renovateit.math.PersonalGreeting
import java.util.Calendar
import kotlinx.coroutines.delay

@Composable internal fun localGreeting(name:String):String{
    fun localHour()=Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val period by produceState(PersonalGreeting.period(localHour())){
        while(true){
            value=PersonalGreeting.period(localHour())
            delay(10_000)
        }
    }
    val res=when(period){
        GreetingPeriod.MORNING->if(name.isBlank())R.string.greeting_morning else R.string.greeting_morning_name
        GreetingPeriod.DAY->if(name.isBlank())R.string.greeting_day else R.string.greeting_day_name
        GreetingPeriod.EVENING->if(name.isBlank())R.string.greeting_evening else R.string.greeting_evening_name
        GreetingPeriod.NIGHT->if(name.isBlank())R.string.greeting_night else R.string.greeting_night_name
    }
    return if(name.isBlank())stringResource(res)else stringResource(res,name)
}

@Composable internal fun PreferredNameSetting(name:String,save:(String)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var draft by rememberSaveable{mutableStateOf("")}
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
        Text(stringResource(R.string.greeting_preferred_name))
        OutlinedButton(onClick={draft=name;open=true},modifier=Modifier.fillMaxWidth()){
            Text(name.ifBlank{stringResource(R.string.greeting_set_name)})
        }
        Text(stringResource(R.string.greeting_name_note),style=MaterialTheme.typography.bodySmall)
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.greeting_preferred_name))},
        text={OutlinedTextField(draft,{draft=it.take(PersonalGreeting.MAX_NAME_LENGTH).filterNot{c->c.isISOControl()||c=='\u2028'||c=='\u2029'}},singleLine=true,label={Text(stringResource(R.string.name))},modifier=Modifier.fillMaxWidth())},
        confirmButton={TextButton(onClick={save(PersonalGreeting.cleanName(draft));open=false}){Text(stringResource(R.string.save))}},
        dismissButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}
