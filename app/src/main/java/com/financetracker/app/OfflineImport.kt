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
 var autoSave by remember{mutableStateOf(false)};var qr by remember{mutableStateOf<ImportRow?>(null)};var text by remember{mutableStateOf("")};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
 var account by remember{mutableLongStateOf(accounts.firstOrNull()?.id?:0)}
 var rows by remember{mutableStateOf(emptyList<ImportRow>())};var selected by remember{mutableStateOf(emptySet<Int>())}
 fun scan(b:Bitmap){busy=true;scope.launch{try{val result=withContext(Dispatchers.IO){
 val scaled=if(maxOf(b.width,b.height)>2400){val ratio=2400f/maxOf(b.width,b.height);Bitmap.createScaledBitmap(b,(b.width*ratio).toInt().coerceAtLeast(1),(b.height*ratio).toInt().coerceAtLeast(1),true)}else b
 val pixels=IntArray(scaled.width*scaled.height);scaled.getPixels(pixels,0,scaled.width,0,0,scaled.width,scaled.height)
 val code=runCatching{com.google.zxing.MultiFormatReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(scaled.width,scaled.height,pixels)))).text}.getOrNull()?.let{fiscalQrRow(it)}

 val folder=File(ctx.filesDir,"tessdata");folder.mkdirs()
 for(lang in listOf("rus","eng")){val file=File(folder,"$lang.traineddata");if(!file.exists())ctx.assets.open("tessdata/$lang.traineddata").use{input->file.outputStream().use{input.copyTo(it)}}}
 val api=TessBaseAPI();try{check(api.init(ctx.filesDir.absolutePath,"rus+eng"));api.setImage(scaled);api.utF8Text.orEmpty() to code}finally{api.recycle()}
 };text=result.first;qr=result.second;rows=if(bank)parseImport(text,true) else receiptItems(text).let{items->if(qr!=null&&(items.isEmpty()||items.sumOf{it.amount}!=qr!!.amount))listOf(qr!!) else items};selected=rows.indices.toSet()
 val total=parseImport(text,false).firstOrNull()
 val reliable=!bank&&rows.isNotEmpty()&&total!=null&&rows.sumOf{it.amount}==total.amount&&rows.all{importCategory(it.note)!="Прочее"}&&(qr==null||qr!!.amount==total.amount)
 if(autoSave&&account!=0L&&reliable){
 val batch=rows.map{FinanceTransaction(accountId=account,amountKopeks=it.amount,category=importCategory(it.note),note=it.note,timestamp=qr?.date?:it.date)}
 val n=dao.importBatch(account,batch)
 selected=emptySet()
 status="Добавлено: "+n+"; возможных повторов: "+(batch.size-n)
 if(n>0){runCatching{android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION,80).let{tone->tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK,180);android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({tone.release()},250)}}}
 }else status=if(rows.isEmpty())"Суммы не найдены. Проверьте фото или исправьте текст." else "Проверьте суммы, категории и дату перед сохранением."}catch(e:Exception){status="Ошибка OCR: "+(e.message?:e.javaClass.simpleName)}finally{busy=false}}}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->importPickerActive=false;if(uri!=null){scope.launch{try{val bitmap=withContext(Dispatchers.IO){ctx.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it)}};if(bitmap!=null)scan(bitmap)}catch(e:Exception){status="Ошибка чтения изображения"}}}}
 val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()){bitmap->importPickerActive=false;if(bitmap!=null)scan(bitmap)}
 AlertDialog(onDismissRequest={if(!busy)close()},title={Text(if(bank)"Импорт банка" else "Чек")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())){
 Button(enabled=!busy,onClick={importPickerActive=true;picker.launch("image/*")}){Text("Выбрать изображение")}
 Button(enabled=!busy,onClick={importPickerActive=true;try{camera.launch(null)}catch(e:Exception){importPickerActive=false;status="Камера недоступна"}}){Text("Камера / QR")}
 Row{Switch(checked=autoSave,onCheckedChange={autoSave=it},enabled=!busy);Text("Автосохранение проверенных чеков",Modifier.padding(8.dp))}
 if(qr!=null)Text("QR чека найден")
 if(busy)CircularProgressIndicator()
 Text(status)
 accounts.forEach{a->Row{RadioButton(account==a.id,{account=a.id});Text(a.name)}}
 OutlinedTextField(text,{text=it},label={Text("Распознанный текст")})
 TextButton(onClick={rows=if(bank)parseImport(text,true) else receiptItems(text);selected=rows.indices.toSet()}){Text("Разобрать текст")}
 rows.forEachIndexed{i,r->Column{Row{Checkbox(i in selected,{v->selected=if(v)selected+i else selected-i});Text(r.note+" • "+r.amount/100.0+" ₽\n"+importCategory(r.note))};TextButton(onClick={rows=rows.mapIndexed{j,x->if(j==i)x.copy(amount=-x.amount)else x}}){Text("Изменить доход/расход")}}}
 }},confirmButton={TextButton(enabled=!busy&&account!=0L&&selected.isNotEmpty(),onClick={busy=true;scope.launch{try{val batch=rows.filterIndexed{i,_->i in selected}.map{FinanceTransaction(accountId=account,amountKopeks=it.amount,category=importCategory(it.note),note=it.note,timestamp=it.date)};val n=dao.importBatch(account,batch);status="Добавлено: $n; возможных повторов: "+(batch.size-n);selected=emptySet()}catch(e:Exception){status="Ошибка сохранения"}finally{busy=false}}}){Text("Сохранить выбранные")}},dismissButton={TextButton(enabled=!busy,onClick=close){Text("Закрыть")}})
}
