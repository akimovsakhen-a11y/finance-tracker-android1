package com.financetracker.app
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.*
import java.io.File
internal var importPickerActive=false
@Composable fun OfflineImport(bank:Boolean,accounts:List<FinanceAccount>,dao:FinanceDao,close:()->Unit){
 val ctx=LocalContext.current;val scope=rememberCoroutineScope()
 var text by remember{mutableStateOf("")};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
 var account by remember{mutableLongStateOf(accounts.firstOrNull()?.id?:0)}
 var rows by remember{mutableStateOf(emptyList<ImportRow>())};var selected by remember{mutableStateOf(emptySet<Int>())}
 fun scan(b:Bitmap){busy=true;scope.launch{try{text=withContext(Dispatchers.IO){
 val folder=File(ctx.filesDir,"tessdata");folder.mkdirs()
 for(lang in listOf("rus","eng")){val file=File(folder,"$lang.traineddata");if(!file.exists())ctx.assets.open("tessdata/$lang.traineddata").use{input->file.outputStream().use{input.copyTo(it)}}}
 val api=TessBaseAPI();try{check(api.init(ctx.filesDir.absolutePath,"rus+eng"));api.setImage(b);api.utF8Text.orEmpty()}finally{api.recycle()}
 };rows=parseImport(text,bank);selected=emptySet();status="Проверьте суммы, направление и дату. Выберите операции."}catch(e:Exception){status="Ошибка распознавания"}finally{busy=false}}}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->importPickerActive=false;if(uri!=null){scope.launch{try{val bitmap=withContext(Dispatchers.IO){ctx.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it)}};if(bitmap!=null)scan(bitmap)}catch(e:Exception){status="Ошибка чтения изображения"}}}}
 AlertDialog(onDismissRequest={if(!busy)close()},title={Text(if(bank)"Импорт банка" else "Чек")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())){
 Button(enabled=!busy,onClick={importPickerActive=true;picker.launch("image/*")}){Text("Выбрать изображение")}
 if(busy)CircularProgressIndicator()
 Text(status)
 accounts.forEach{a->Row{RadioButton(account==a.id,{account=a.id});Text(a.name)}}
 OutlinedTextField(text,{text=it},label={Text("Распознанный текст")})
 TextButton(onClick={rows=parseImport(text,bank);selected=emptySet()}){Text("Разобрать текст")}
 rows.forEachIndexed{i,r->Column{Row{Checkbox(i in selected,{v->selected=if(v)selected+i else selected-i});Text(r.note+" • "+r.amount/100.0+" ₽")};TextButton(onClick={rows=rows.mapIndexed{j,x->if(j==i)x.copy(amount=-x.amount)else x}}){Text("Изменить доход/расход")}}}
 }},confirmButton={TextButton(enabled=!busy&&account!=0L&&selected.isNotEmpty(),onClick={busy=true;scope.launch{try{val batch=rows.filterIndexed{i,_->i in selected}.map{FinanceTransaction(accountId=account,amountKopeks=it.amount,category=importCategory(it.note),note=it.note,timestamp=it.date)};val n=dao.importBatch(account,batch);status="Добавлено: $n; возможных повторов: "+(batch.size-n);selected=emptySet()}catch(e:Exception){status="Ошибка сохранения"}finally{busy=false}}}){Text("Сохранить выбранные")}},dismissButton={TextButton(enabled=!busy,onClick=close){Text("Закрыть")}})
}
