package fi.vladi.renovateit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.backup.*
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.settings.*
import kotlinx.coroutines.*
import java.io.File

@Composable internal fun BackupScreen(repo:ProjectRepository,preferences:SettingsRepository,settings:UserSettings,onBusy:(Boolean)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var preview by remember{mutableStateOf<BackupData?>(null)}
    var selected by remember{mutableStateOf<Set<String>>(emptySet())}
    var restoreSettings by remember{mutableStateOf(false)}
    var restoreCatalog by remember{mutableStateOf(true)}
    var confirm by remember{mutableStateOf(false)}
    var status by remember{mutableIntStateOf(0)}
    var imported by remember{mutableIntStateOf(0)}
    LaunchedEffect(busy){onBusy(busy)}
    DisposableEffect(Unit){onDispose{onBusy(false)}}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){uri->
        if(uri!=null&&!busy){
            busy=true;status=0
            scope.launch{
                try{
                    val data=BackupBridge.export(repo.backupSnapshots(),settings).copy(catalog=fi.vladi.renovateit.math.CatalogCodec.encode(preferences.catalogSnapshot()))
                    runInterruptible(Dispatchers.IO){
                        val temp=File.createTempFile("renovate-export-",".zip",context.cacheDir)
                        try{
                            BackupArchive.write(data,temp.outputStream())
                            BackupArchive.read(temp)
                            val out=context.contentResolver.openOutputStream(uri,"wt")?:error("No output")
                            out.use{target->temp.inputStream().use{it.copyTo(target)}}
                        }finally{temp.delete()}
                    }
                    status=1
                }catch(e:CancellationException){throw e}catch(_:Exception){status=3}finally{busy=false}
            }
        }
    }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null&&!busy){
            busy=true;status=0;preview=null;selected=emptySet();restoreSettings=false;restoreCatalog=true
            scope.launch{
                try{
                    val data=runInterruptible(Dispatchers.IO){
                        val temp=File.createTempFile("renovate-import-",".zip",context.cacheDir)
                        try{
                            val input=context.contentResolver.openInputStream(uri)?:error("No input")
                            input.use{BackupArchive.stage(it,temp)}
                            BackupArchive.read(temp)
                        }finally{temp.delete()}
                    }
                    preview=data;selected=data.projects.map{it.id}.toSet()
                }catch(e:CancellationException){throw e}catch(_:Exception){status=4}finally{busy=false}
            }
        }
    }
    fun restore(){
        val data=preview?:return
        if(busy)return
        val ids=selected;val applySettings=restoreSettings;val applyCatalog=restoreCatalog
        busy=true;status=0;confirm=false;imported=0
        scope.launch{
            try{
                val values=runInterruptible(Dispatchers.Default){BackupBridge.imports(data,ids)}
                if(applyCatalog)data.catalog?.let{preferences.mergeMaterials(fi.vladi.renovateit.math.CatalogCodec.decode(it))}
                repo.importSnapshots(values)
                imported=values.size
                preview=null;selected=emptySet()
                status=2
                if(applySettings){
                    try{preferences.restore(UserSettings(data.settings.language,data.settings.chosen,UnitSystem.valueOf(data.settings.units),storeCountry=data.settings.storeCountry.orEmpty(),preferredName=data.settings.preferredName.orEmpty()),restoreCountry=data.settings.storeCountry!=null,restoreName=data.settings.preferredName!=null)}
                    catch(e:CancellationException){throw e}catch(_:Exception){status=5}
                }
            }catch(e:CancellationException){throw e}catch(_:Exception){status=3}finally{busy=false}
        }
    }
    Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(stringResource(R.string.backup_note))
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        when(status){
            1->Text(stringResource(R.string.backup_exported))
            2->Text(stringResource(R.string.backup_imported,imported))
            3->Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
            4->Text(stringResource(R.string.backup_invalid),color=MaterialTheme.colorScheme.error)
            5->Text(stringResource(R.string.backup_settings_failed,imported),color=MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Button(enabled=!busy,onClick={export.launch("RenovateIt-backup.zip")}){Text(stringResource(R.string.backup_export))}
            OutlinedButton(enabled=!busy,onClick={load.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))}){Text(stringResource(R.string.backup_open))}
        }
        val p=preview
        if(p!=null){
            Text(stringResource(R.string.backup_preview),style=MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.backup_counts,p.projects.size,p.projects.sumOf{it.rooms.size}))
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(enabled=!busy,onClick={selected=p.projects.map{it.id}.toSet()}){Text(stringResource(R.string.backup_all))}
                TextButton(enabled=!busy,onClick={selected=emptySet()}){Text(stringResource(R.string.backup_none))}
            }
            LazyColumn(Modifier.weight(1f)){
                items(p.projects,key={it.id}){project->
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(project.id in selected,onCheckedChange={v->selected=if(v)selected+project.id else selected-project.id},enabled=!busy)
                        Column(Modifier.weight(1f)){
                            Text(project.name+(if(project.template)" · "+stringResource(R.string.shop_template)else ""))
                            Text(stringResource(R.string.backup_detail,project.rooms.size,project.rooms.sumOf{it.calculations.size},project.rooms.sumOf{it.history.size}),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(restoreSettings,{restoreSettings=it},enabled=!busy)
                Column{
                    Text(stringResource(R.string.backup_settings))
                    Text((SettingsRepository.languages[p.settings.language]?:p.settings.language)+" · "+stringResource(if(p.settings.units=="METRIC")R.string.metric else R.string.imperial),style=MaterialTheme.typography.bodySmall)
                }
            }
            if(p.catalog!=null)Row(verticalAlignment=Alignment.CenterVertically){Checkbox(restoreCatalog,{restoreCatalog=it},enabled=!busy);Text(stringResource(R.string.catalog_restore))}
            Button(enabled=!busy&&(selected.isNotEmpty()||restoreSettings||(restoreCatalog&&p.catalog!=null)),onClick={confirm=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.backup_import))}
        }
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(stringResource(R.string.backup_import))},
        text={Text(stringResource(R.string.backup_confirm,selected.size))},
        confirmButton={TextButton(onClick={restore()}){Text(stringResource(R.string.backup_import))}},
        dismissButton={TextButton(onClick={confirm=false}){Text(stringResource(R.string.cancel))}})
}
