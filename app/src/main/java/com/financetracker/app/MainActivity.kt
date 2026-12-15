package com.financetracker.app
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.*
import java.text.NumberFormat
import java.util.Locale
import java.math.BigDecimal

class MainActivity:ComponentActivity(){override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{AuthGate()}}}
private fun money(n:Long)=walletMoney(n)
private fun parse(s:String):Long?=try{(calculate(s)?:throw IllegalArgumentException()).setScale(2,java.math.RoundingMode.HALF_UP).movePointRight(2).longValueExact().takeIf{it>=0 && it<=99999999999999L}}catch(e:Exception){null}
@Composable fun FinanceApp(endpoint:String="",token:String="",onLogout:()->Unit={}){
 val context=LocalContext.current
 val dao=remember{FinanceDatabase.get(context).dao()}
 val accounts by dao.accounts().collectAsState(emptyList())
 val tx by dao.transactions().collectAsState(emptyList())
 val debts by dao.debts().collectAsState(emptyList())
 val scope=rememberCoroutineScope()
 val prefs=remember{context.getSharedPreferences("ui",0)}
 var theme by remember{mutableStateOf(prefs.getString("theme","Светлая")?:"Светлая")}
 var wallpaper by remember{mutableStateOf(prefs.getString("wallpaper","Обычные")?:"Обычные")}
 var tab by remember{mutableIntStateOf(0)}
 var dialog by remember{mutableIntStateOf(0)}
 var receiptNote by remember{mutableStateOf("")}
 var receiptAmount by remember{mutableStateOf("")}
 val wide=LocalConfiguration.current.screenWidthDp>=600
 val dark=theme=="Тёмная"||theme=="AMOLED"||(theme=="Системная"&&isSystemInDarkTheme())
 val accent=when(wallpaper){"Мята"->Color(0xFF16856E);"Лаванда"->Color(0xFF7956B1);"Персик"->Color(0xFFAD5B36);else->Color(0xFF2563EB)}
 val scheme=if(theme=="AMOLED")darkColorScheme(primary=Color(0xFF7BB9FF),background=Color.Black,surface=Color.Black)
 else if(dark)darkColorScheme(primary=Color(0xFF8CB8FF))
 else lightColorScheme(primary=accent,background=when(wallpaper){"Мята"->Color(0xFFEAF7F1);"Лаванда"->Color(0xFFF4EFFB);"Персик"->Color(0xFFFFF3E9);else->Color(0xFFF5F7FB)},surface=Color.White)
 val total=accounts.sumOf{it.openingBalanceKopeks}+tx.sumOf{it.amountKopeks}
 val expenses=tx.filter{it.amountKopeks<0}
 val income=tx.filter{it.amountKopeks>0}.sumOf{it.amountKopeks}
 val spent=expenses.sumOf{-it.amountKopeks}
 val today=LocalDate.now()
 val todayTx=tx.filter{Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()==today}
 val todaySpent=todayTx.filter{it.amountKopeks<0}.sumOf{-it.amountKopeks}
 val todayIncome=todayTx.filter{it.amountKopeks>0}.sumOf{it.amountKopeks}
 val defaults=WALLET_CATEGORIES
 var categories by remember{mutableStateOf((defaults+(prefs.getStringSet("categories",emptySet())?:emptySet())).distinct().sorted())}
 MaterialTheme(colorScheme=scheme){
 Scaffold(topBar={Surface{Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text("Мой кошелёк",style=MaterialTheme.typography.headlineSmall)}}},bottomBar={if(!wide)NavigationBar{listOf("Главная","Операции","Аналитика","Долги","Настройки").forEachIndexed{i,s->NavigationBarItem(selected=tab==i,onClick={tab=i},icon={Text(listOf("⌂","≡","◉","⇄","⚙")[i])},label={Text(s)})}}},floatingActionButton={if(tab<2)FloatingActionButton(onClick={dialog=2}){Text("＋")}}){p->
 Row(Modifier.fillMaxSize().padding(p)){
 if(wide)NavigationRail{listOf("Главная","Операции","Аналитика","Долги","Настройки").forEachIndexed{i,label->NavigationRailItem(selected=tab==i,onClick={tab=i},icon={Text(listOf("⌂","≡","◉","⇄","⚙")[i])},label={Text(label)})}}
 Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max=760.dp).fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
 when(tab){
 0->{
 Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){Column(Modifier.padding(22.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text("Всего в кошельках");Text(money(total),style=MaterialTheme.typography.headlineLarge)}}
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
 Card(Modifier.weight(1f)){Column(Modifier.padding(14.dp)){Text("Доходы сегодня");Text(money(todayIncome),style=MaterialTheme.typography.titleMedium,color=Color(0xFF16834F))}}
 Card(Modifier.weight(1f)){Column(Modifier.padding(14.dp)){Text("Расходы сегодня");Text(money(todaySpent),style=MaterialTheme.typography.titleMedium,color=Color(0xFFD04B53))}}
 }
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
 Button(onClick={dialog=6},modifier=Modifier.weight(1f)){Text("＋ Доход")}
 Button(onClick={dialog=2},modifier=Modifier.weight(1f)){Text("− Расход")}
 }
 Text("Мои счета",style=MaterialTheme.typography.titleLarge)
 accounts.forEach{a->Card(Modifier.fillMaxWidth()){Text(a.name+"     "+money(a.openingBalanceKopeks+tx.filter{it.accountId==a.id}.sumOf{it.amountKopeks}),Modifier.padding(16.dp))}}
 OutlinedButton(onClick={dialog=1}){Text("＋ Добавить кошелёк")}
 Text("Последние операции",style=MaterialTheme.typography.titleLarge)
 tx.take(6).forEach{t->TransactionRow(t)}
 if(tx.isEmpty())Text("Здесь будут ваши доходы и расходы.")
 }
 1->{Text("Все операции",style=MaterialTheme.typography.headlineSmall);tx.forEach{TransactionRow(it)};if(tx.isEmpty())Text("Пока нет операций")}
 2->{CategoryAnalytics(expenses);HorizontalDivider();Text("Общий доход: "+money(income))}
 3->{DebtScreen(dao,debts)}
 4->{
 Text("Оформление",style=MaterialTheme.typography.titleLarge)
 Text("Тема")
 listOf("Светлая","Тёмная","Системная","AMOLED").forEach{s->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=theme==s,onClick={theme=s;prefs.edit().putString("theme",s).apply()});Text(s)}}
 Text("Фон и акцент")
 listOf("Обычные","Мята","Лаванда","Персик").forEach{s->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=wallpaper==s,onClick={wallpaper=s;prefs.edit().putString("wallpaper",s).apply()});Text(s)}}
 HorizontalDivider();Text("Категории",style=MaterialTheme.typography.titleLarge)
 Button(onClick={dialog=3}){Text("＋ Добавить категорию / подкатегорию")}
 categories.groupBy{it.substringBefore("/")}.forEach{(parent,children)->
 Text(parent,style=MaterialTheme.typography.titleMedium)
 children.forEach{Text("  "+it.substringAfter("/","").replace("/","  →  "))}
 }
 HorizontalDivider();WalletTools(dao,accounts,tx,debts)
 HorizontalDivider();OutlinedButton(onClick=onLogout){Text("Выйти")}
 Text("Авторизация доступна через сервер. В локальном режиме данные остаются на устройстве.",style=MaterialTheme.typography.bodySmall)
 }
 }
 }
 }
 }
 if(dialog==3){var parent by remember{mutableStateOf("")};var child by remember{mutableStateOf("")};var leaf by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest={dialog=0},title={Text("Новая категория")},text={Column(Modifier.verticalScroll(rememberScrollState())){
 OutlinedTextField(parent,{parent=it},label={Text("Категория")})
 OutlinedTextField(child,{child=it},label={Text("Подкатегория")})
 OutlinedTextField(leaf,{leaf=it},label={Text("Уточнение (необязательно)")})
 }},confirmButton={TextButton(enabled=parent.isNotBlank(),onClick={
 val item=listOf(parent,child,leaf).map{it.trim().replace("/","")}.filter{it.isNotBlank()}.joinToString("/")
 categories=(categories+item).distinct().sorted()
 prefs.edit().putStringSet("categories",(categories-defaults.toSet()).toSet()).apply();dialog=0
 }){Text("Добавить")}},dismissButton={TextButton(onClick={dialog=0}){Text("Отмена")}})
 }
 if(dialog==1||dialog==2||dialog==6){val isAccount=dialog==1;var name by remember{mutableStateOf(receiptNote)};var amount by remember{mutableStateOf(receiptAmount)};var incomeMode by remember{mutableStateOf(dialog==6)};var selected by remember{mutableLongStateOf(accounts.firstOrNull()?.id?:0L)};var category by remember{mutableStateOf(if(dialog==6)"Зарплата/Основная" else "Продукты/Супермаркет")};var photo by remember{mutableStateOf("")}
 val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
 if(uri!=null){runCatching{context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)};photo=uri.toString()}
 }
 AlertDialog(onDismissRequest={dialog=0},title={Text(if(isAccount)"Новый кошелёк" else if(incomeMode)"Добавить доход" else "Добавить расход")},text={
 Column(Modifier.heightIn(max=(LocalConfiguration.current.screenHeightDp*0.57f).dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
 if(isAccount)OutlinedTextField(name,{name=it},label={Text("Название кошелька")})
 else {
 OutlinedTextField(name,{name=it},label={Text("Комментарий")})
 Row{Text("Доход");Switch(incomeMode,{incomeMode=it;category=if(it)"Зарплата/Основная" else "Продукты/Супермаркет"})}
 }
 Text(amount.ifBlank{"0"}+" ₽",style=MaterialTheme.typography.headlineSmall)
 listOf(listOf("7","8","9","÷"),listOf("4","5","6","×"),listOf("1","2","3","−"),listOf(",","0","⌫","+"),listOf("C","(",")","="),listOf("%")).forEach{keys->
 Row(Modifier.fillMaxWidth()){keys.forEach{k->TextButton(modifier=Modifier.weight(1f),contentPadding=PaddingValues(0.dp),onClick={amount=when(k){"C"->"";"⌫"->amount.dropLast(1);"="->calculate(amount)?.toPlainString()?:amount;else->if(amount.length<60)amount+k else amount}}){Text(k)}}}
 }
 if(!isAccount){
 Text("Кошелёк",style=MaterialTheme.typography.titleMedium)
 accounts.forEach{a->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected==a.id,{selected=a.id});Text(a.name)}}
 Text("Категория",style=MaterialTheme.typography.titleMedium)
 val suggested=categories.filter{if(incomeMode)it.startsWith("Зарплата")||it.startsWith("Доход") else !it.startsWith("Зарплата")&&!it.startsWith("Доход")}
 suggested.forEach{c->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(category==c,{category=c});Text(c)}}
 OutlinedButton(onClick={photoPicker.launch(arrayOf("image/*"))}){Text(if(photo.isBlank())"＋ Прикрепить фото" else "✓ Фото прикреплено")}
 }
 }
 },confirmButton={TextButton(enabled=parse(amount)!=null&&(if(isAccount)name.isNotBlank() else selected!=0L&&(parse(amount)?:0)>0),onClick={
 val n=parse(amount)?:0L;scope.launch{
 if(isAccount)dao.addAccount(FinanceAccount(name=name.trim(),openingBalanceKopeks=n))
 else dao.addTransaction(FinanceTransaction(accountId=selected,amountKopeks=if(incomeMode)n else -n,category=category,note=name,photoUri=photo))
 };receiptNote="";receiptAmount="";dialog=0
 }){Text("Сохранить")}},dismissButton={TextButton(onClick={dialog=0}){Text("Отмена")}})
 }
 }
}

@Composable private fun TransactionRow(t:FinanceTransaction){
 val context=LocalContext.current
 Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
 Text(t.category,modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
 Text(money(t.amountKopeks),color=if(t.amountKopeks>=0)Color(0xFF16834F) else Color(0xFFD04B53))
 }
 if(t.note.isNotBlank())Text(t.note)
 Text(Instant.ofEpochMilli(t.timestamp).atZone(ZoneId.systemDefault()).toLocalDate().toString(),style=MaterialTheme.typography.bodySmall)
 if(t.photoUri.isNotBlank())TextButton(onClick={
 runCatching{val intent=android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(t.photoUri));intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);context.startActivity(intent)}
 }){Text("📷 Открыть фото")}
 }}
}
private fun calculate(input:String):BigDecimal?=try{
 val s=input.replace(',','.').replace('×','*').replace('÷','/').replace('−','-')
 var p=0;val mc=java.math.MathContext.DECIMAL128
 class Parser {
 fun factor():BigDecimal {var n=base();while(p<s.length&&s[p]=='%'){p++;n=n.movePointLeft(2)};return n}
 fun base():BigDecimal{
 if(p<s.length&&s[p]=='-'){p++;return factor().negate()}
 if(p<s.length&&s[p]=='('){p++;val n=expr();require(p<s.length&&s[p++]==')');return n}
 val start=p;while(p<s.length&&(s[p].isDigit()||s[p]=='.'))p++
 require(p>start);return s.substring(start,p).toBigDecimal()
 }
 fun term():BigDecimal{var n=factor();while(p<s.length&&(s[p]=='*'||s[p]=='/')){val op=s[p++];val b=factor();n=if(op=='*')n.multiply(b,mc)else n.divide(b,mc)};return n}
 fun expr():BigDecimal{var n=term();while(p<s.length&&(s[p]=='+'||s[p]=='-')){val op=s[p++];val b=term();n=if(op=='+')n.add(b,mc)else n.subtract(b,mc)};return n}
 }
 val n=Parser().expr();require(p==s.length);n.stripTrailingZeros()
}catch(e:Exception){null}
