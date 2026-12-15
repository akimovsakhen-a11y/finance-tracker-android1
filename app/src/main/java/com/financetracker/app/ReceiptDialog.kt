package com.financetracker.app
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
import kotlinx.coroutines.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

@Composable fun ReceiptDialog(endpoint:String,token:String,close:()->Unit,bankMode:Boolean=false,accept:(String,String)->Unit){
 val ctx=LocalContext.current
 val scope=rememberCoroutineScope()
 var note by remember{mutableStateOf("")}
 var amount by remember{mutableStateOf("")}
 var status by remember{mutableStateOf("")}
 var chosenLine by remember{mutableStateOf("")}
 var bank by remember{mutableStateOf("Сбербанк")}
 var busy by remember{mutableStateOf(false)}
 fun scan(bitmap:Bitmap){busy=true;scope.launch{try{note=withContext(Dispatchers.IO){
 require(token.isNotBlank()&&endpoint.startsWith("https://"))
 val bytes=ByteArrayOutputStream().also{bitmap.compress(Bitmap.CompressFormat.JPEG,85,it)}.toByteArray()
 val c=URL(endpoint.trimEnd('/')+"/v1/receipts/ocr").openConnection() as HttpsURLConnection
 try{c.instanceFollowRedirects=false;c.requestMethod="POST";c.connectTimeout=10000;c.readTimeout=35000;c.doOutput=true;c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type","image/jpeg");c.outputStream.use{it.write(bytes)};require(c.responseCode==200);JSONObject(c.inputStream.bufferedReader().use{it.readText()}).getString("text")}finally{c.disconnect()}
 };status=if(bankMode)"Выберите распознанную строку операции и проверьте сумму." else "Проверьте распознанный текст и итоговую сумму";amount=if(bankMode)"" else Regex("(?im)(?:ИТОГО|ИТОГ|TOTAL)\\s*[:=]?\\s*(\\d+[.,]\\d{2})").find(note)?.groupValues?.get(1)?:""}catch(e:Exception){status="Распознавание недоступно. Нужен подключённый сервер."}finally{busy=false}}}
 val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()){b->if(b!=null)scan(b)}
 val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null){scope.launch{try{val b=withContext(Dispatchers.IO){ctx.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it)}};if(b!=null)scan(b)}catch(e:Exception){status="Не удалось открыть фото"}}}}
 AlertDialog(onDismissRequest=close,title={Text(if(bankMode)"Импорт скриншота банка" else "Сканирование чека")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
 if(bankMode){listOf("Сбербанк","ВТБ","Т-Банк").forEach{b->Row{RadioButton(bank==b,{bank=b});Text(b,Modifier.padding(12.dp))}}}
 Row{TextButton(onClick={camera.launch(null)},enabled=!busy&&token.isNotBlank()&&!bankMode){Text("Камера")};TextButton(onClick={gallery.launch("image/*")},enabled=!busy&&token.isNotBlank()){Text("Галерея")}}
 if(busy)CircularProgressIndicator()
 Text(status)
 if(token.isBlank())Text("Для OCR войдите на сервер.")
 if(bankMode){
 val candidates=note.lineSequence().map{it.trim()}.filter{it.isNotBlank()}.mapNotNull{line->
 val match=Regex("""([+−-]?\s*\d[\d \u00A0]*[.,]\d{2})\s*(?:₽|руб\.?|RUB)?\s*$""").find(line)
 match?.let{line to it.groupValues[1].replace(" ","").replace("\u00A0","").trimStart('+','-','−')}
 }.distinct().take(50).toList()
 candidates.forEach{(line,value)->Row{RadioButton(chosenLine==line,{chosenLine=line;amount=value});Text(line,Modifier.padding(8.dp))}}
 }
 OutlinedTextField(note,{note=it;chosenLine=""},label={Text(if(bankMode)"Распознанные операции" else "Товары и цены")})
 OutlinedTextField(amount,{amount=it},label={Text("Итого, ₽")})
 }},confirmButton={TextButton(enabled=!busy&&note.isNotBlank()&&amount.isNotBlank(),onClick={accept(if(bankMode)bank+"\n"+chosenLine.ifBlank{note} else note,amount)}){Text("Проверить и добавить")}},dismissButton={TextButton(onClick=close){Text("Отмена")}})
}
