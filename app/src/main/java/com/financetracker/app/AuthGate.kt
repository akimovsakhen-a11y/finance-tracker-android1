package com.financetracker.app
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

@Composable fun AuthGate(){
 var token by remember{mutableStateOf("")}
 var offline by remember{mutableStateOf(false)}
 var endpoint by remember{mutableStateOf("")}
 var email by remember{mutableStateOf("")}
 var password by remember{mutableStateOf("")}
 var message by remember{mutableStateOf("")}
 var busy by remember{mutableStateOf(false)}
 var reset by remember{mutableStateOf(false)}
 var code by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 if(offline||token.isNotEmpty()){FinanceApp(endpoint,token,onLogout={val old=token;token="";offline=false;password="";scope.launch{if(old.isNotBlank())runCatching{withContext(Dispatchers.IO){logoutRequest(endpoint,old)}}}});return}
 MaterialTheme{
 Surface(Modifier.fillMaxSize()){
 Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max=480.dp).fillMaxWidth().padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Учёт финансов",style=MaterialTheme.typography.headlineLarge)
 Text("Вход в аккаунт")
 OutlinedTextField(endpoint,{endpoint=it},label={Text("HTTPS-адрес сервера")},singleLine=true,modifier=Modifier.fillMaxWidth())
 OutlinedTextField(email,{email=it},label={Text("Email")},singleLine=true,modifier=Modifier.fillMaxWidth())
 OutlinedTextField(password,{password=it},label={Text("Пароль (от 12 символов)")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth())
 fun submit(register:Boolean){busy=true;message="";scope.launch{try{val result=withContext(Dispatchers.IO){authRequest(endpoint,email,password,register)};if(register)message="Аккаунт создан. Войдите." else {token=result.getString("access_token");password=""}}catch(e:Exception){message="Не удалось выполнить запрос. Проверьте адрес сервера и данные."}finally{busy=false}}}
 Button(onClick={submit(false)},enabled=!busy&&email.isNotBlank()&&password.length>=12&&endpoint.startsWith("https://"),modifier=Modifier.fillMaxWidth()){Text("Войти")}
 OutlinedButton(onClick={submit(true)},enabled=!busy&&email.isNotBlank()&&password.length>=12&&endpoint.startsWith("https://"),modifier=Modifier.fillMaxWidth()){Text("Регистрация")}
 TextButton(onClick={reset=!reset}){Text("Восстановить пароль")}
 if(reset){
 OutlinedTextField(code,{code=it},label={Text("Код из письма")},modifier=Modifier.fillMaxWidth())
 fun recover(confirm:Boolean){busy=true;scope.launch{try{withContext(Dispatchers.IO){resetRequest(endpoint,if(confirm)"confirm" else "request",if(confirm)JSONObject().put("token",code).put("password",password) else JSONObject().put("email",email))};message=if(confirm)"Пароль изменён. Войдите снова." else "Если аккаунт существует, код будет отправлен.";if(confirm){reset=false;code="";password=""}}catch(e:Exception){message="Не удалось восстановить пароль."}finally{busy=false}}}
 OutlinedButton(onClick={recover(false)},enabled=!busy&&email.isNotBlank()&&endpoint.startsWith("https://")){Text("Отправить код")}
 OutlinedButton(onClick={recover(true)},enabled=!busy&&code.length>=32&&password.length>=12&&endpoint.startsWith("https://")){Text("Установить новый пароль")}
 }
 if(busy)CircularProgressIndicator()
 Text(message)
 TextButton(onClick={offline=true}){Text("Локальный режим (без синхронизации)")}
 Text("Тестовая версия: сервер необходимо развернуть отдельно. Локальные данные не синхронизируются.")
 }
 }
 }
}
private fun authRequest(endpoint:String,email:String,password:String,register:Boolean):JSONObject{
 val url=URL(endpoint.trimEnd('/')+"/v1/auth/"+if(register)"register" else "login")
 require(url.protocol=="https"&&url.userInfo==null)
 val c=url.openConnection() as HttpsURLConnection
 try{
 c.instanceFollowRedirects=false;c.connectTimeout=10000;c.readTimeout=10000;c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","application/json")
 c.outputStream.use{it.write(JSONObject().put("email",email).put("password",password).toString().toByteArray(Charsets.UTF_8))}
 require(c.responseCode in 200..299)
 return JSONObject(c.inputStream.bufferedReader().use{it.readText()})
 }finally{c.disconnect()}
}

private fun logoutRequest(endpoint:String,token:String){
 val c=URL(endpoint.trimEnd('/')+"/v1/auth/logout").openConnection() as HttpsURLConnection
 try{c.instanceFollowRedirects=false;c.requestMethod="POST";c.connectTimeout=10000;c.readTimeout=10000;c.setRequestProperty("Authorization","Bearer "+token);require(c.responseCode in 200..299)}finally{c.disconnect()}
}

private fun resetRequest(endpoint:String,action:String,data:JSONObject){
 val url=URL(endpoint.trimEnd('/')+"/v1/auth/reset/"+action)
 require(url.protocol=="https"&&url.userInfo==null)
 val c=url.openConnection() as HttpsURLConnection
 try{c.instanceFollowRedirects=false;c.requestMethod="POST";c.connectTimeout=10000;c.readTimeout=20000;c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.outputStream.use{it.write(data.toString().toByteArray(Charsets.UTF_8))};require(c.responseCode in 200..299)}finally{c.disconnect()}
}
