package com.financetracker.app
import android.util.Base64
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.security.SecureRandom
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.*
private fun derive(password:String,salt:ByteArray):ByteArray {
 val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
 return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
}
@Composable fun LocalLock(activity:FragmentActivity, unlocked:Boolean, unlock:()->Unit, content:@Composable ()->Unit){
 val prefs=remember{activity.getSharedPreferences("local_lock",0)}
 var configured by remember{mutableStateOf(prefs.contains("verifier"))}
 var password by remember{mutableStateOf("")}
 var repeat by remember{mutableStateOf("")}
 var error by remember{mutableStateOf("")}
 var busy by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 if(unlocked){content();return}
 MaterialTheme { Surface(Modifier.fillMaxSize()) { Column(Modifier.padding(24.dp).imePadding(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
 Text(if(configured) "Разблокировать" else "Создать пароль")
 OutlinedTextField(password,{password=it},label={Text("Пароль")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
 if(!configured) OutlinedTextField(repeat,{repeat=it},label={Text("Повторите пароль")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
 Button(enabled=!busy&&password.length>=8&&(configured||password==repeat),onClick={busy=true;scope.launch{try{
 val ok=withContext(Dispatchers.Default){
 if(!configured){val salt=ByteArray(32).also{SecureRandom().nextBytes(it)};prefs.edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP)).putString("verifier",Base64.encodeToString(derive(password,salt),Base64.NO_WRAP)).commit()}
 else {val salt=Base64.decode(prefs.getString("salt","")!!,Base64.NO_WRAP);MessageDigest.isEqual(derive(password,salt),Base64.decode(prefs.getString("verifier","")!!,Base64.NO_WRAP))}
 };if(ok){configured=true;password="";repeat="";unlock()}else error="Неверный пароль"
 }catch(e:Exception){error="Не удалось проверить пароль"}finally{busy=false}}}){Text(if(configured)"Войти" else "Сохранить пароль")}
 if(configured&&BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)==BiometricManager.BIOMETRIC_SUCCESS){
 OutlinedButton(onClick={val prompt=BiometricPrompt(activity,ContextCompat.getMainExecutor(activity),object:BiometricPrompt.AuthenticationCallback(){override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){password="";unlock()}});prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Учёт финансов").setNegativeButtonText("Использовать пароль").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build())}){Text("Войти по биометрии")}
 };Text(error)
 } } }
}