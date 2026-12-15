package com.financetracker.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.*
import java.text.NumberFormat
import java.util.Locale
class MainActivity:androidx.fragment.app.FragmentActivity(){ private var unlocked by mutableStateOf(false); override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);setContent{LocalLock(this,unlocked,{unlocked=true}){FinanceApp(onLogout={unlocked=false})}}}; override fun onStop(){super.onStop();if(!importPickerActive)unlocked=false}}
private fun money(n:Long)=NumberFormat.getCurrencyInstance(Locale.forLanguageTag("ru-RU")).format(n/100.0)
private fun parse(s:String):Long?=try{(calculate(s)?:throw IllegalArgumentException()).setScale(2,java.math.RoundingMode.HALF_UP).movePointRight(2).longValueExact().takeIf{it>=0 && it<=99999999999999L}}catch(e:Exception){null}
@Composable fun FinanceApp(endpoint:String="",token:String="",onLogout:()->Unit={}){
 val context=LocalContext.current
 val dao=remember{FinanceDatabase.get(context).dao()}
 val accounts by dao.accounts().collectAsState(emptyList())
 val tx by dao.transactions().collectAsState(emptyList())
 val scope=rememberCoroutineScope()
 val prefs=remember{context.getSharedPreferences("ui",0)}
 var theme by remember{mutableStateOf(prefs.getString("theme","Banking Pro")?:"Banking Pro")}
 var tab by rememberSaveable{mutableIntStateOf(0)}
 val wide=LocalConfiguration.current.screenWidthDp>=600
 var dialog by remember{mutableIntStateOf(0)}
 var receiptNote by remember{mutableStateOf("")}
 var receiptAmount by remember{mutableStateOf("")}
 val dark=theme=="Premium"||theme=="Тёмная"||theme=="AMOLED"||(theme=="Системная"&&isSystemInDarkTheme())
 val accent=when(theme){"Синяя"->Color(0xFF1769AA);"Зелёная"->Color(0xFF227A51);"Minimal Finance"->Color(0xFF667F72);else->Color(0xFF192D50)}
 val scheme=if(theme=="AMOLED")darkColorScheme(background=Color.Black,surface=Color.Black) else if(dark)darkColorScheme(primary=Color(0xFF65D6A5)) else lightColorScheme(primary=accent,background=if(theme=="Minimal Finance")Color(0xFFF8F3EC) else Color(0xFFF1F4F9),surface=Color.White)
 val total=accounts.sumOf{it.openingBalanceKopeks}+tx.sumOf{it.amountKopeks}
 val expenses=tx.filter{it.amountKopeks<0}
 val today=expenses.filter{Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()==LocalDate.now()}.sumOf{-it.amountKopeks}
 val dailyIncome=tx.filter{it.amountKopeks>0 && Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()==LocalDate.now()}.sumOf{it.amountKopeks}
 val defaults=listOf("Продукты/Молочные продукты","Продукты/Мясо и рыба","Продукты/Овощи и фрукты","Продукты/Супермаркет","Транспорт/Такси","Автомобиль/Бензин","Автомобиль/Ремонт","Кафе/Рестораны","Жильё/ЖКХ","Здоровье/Аптеки","Покупки/Одежда","Развлечения/Подписки","Путешествия/Билеты","Связь/Интернет","Животные/Корм","Зарплата","Премия","Прочее")
 var categories by remember{mutableStateOf(defaults+(prefs.getStringSet("categories",emptySet())?:emptySet()).sorted())}
 MaterialTheme(colorScheme=scheme){
 Scaffold(topBar={Surface{Text("Учёт финансов",Modifier.padding(20.dp),style=MaterialTheme.typography.headlineSmall)}},bottomBar={if(!wide)NavigationBar{listOf("Главная","Операции","Аналитика","Настройки").forEachIndexed{i,s->NavigationBarItem(selected=tab==i,onClick={tab=i},icon={Text(listOf("⌂","≡","◉","⚙")[i],style=MaterialTheme.typography.headlineSmall)},label={Text(s)})}}},floatingActionButton={if(tab<2)FloatingActionButton(onClick={dialog=2}){Text("+")}}){p->
 Row(Modifier.fillMaxSize().padding(p)){if(wide)NavigationRail{listOf("Главная","Операции","Аналитика","Настройки").forEachIndexed{i,label->NavigationRailItem(selected=tab==i,onClick={tab=i},icon={Text(listOf("⌂","≡","◉","⚙")[i])},label={Text(label)})}};Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max=760.dp).fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 when(tab){
 0->{Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){Column(Modifier.padding(if(wide)24.dp else 16.dp)){Text("Общий баланс");Text(money(total),style=MaterialTheme.typography.headlineLarge);}}
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Card(Modifier.weight(1f)){Column(Modifier.padding(12.dp)){Text("Доход сегодня");Text(money(dailyIncome),color=Color(0xFF16834F),style=MaterialTheme.typography.titleMedium)}};Card(Modifier.weight(1f)){Column(Modifier.padding(12.dp)){Text("Расход сегодня");Text(money(today),color=Color(0xFFCE4545),style=MaterialTheme.typography.titleMedium)}}}
 Text("Мои счета",style=MaterialTheme.typography.titleLarge)
 accounts.forEach{a->Card(Modifier.fillMaxWidth()){Text(a.name+" • "+money(a.openingBalanceKopeks+tx.filter{it.accountId==a.id}.sumOf{it.amountKopeks}),Modifier.padding(16.dp))}}
 OutlinedButton(onClick={dialog=1}){Text("Добавить счёт")}
 Text("Расходы сегодня",style=MaterialTheme.typography.titleLarge);expenses.filter{Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()==LocalDate.now()}.groupBy{it.category.substringBefore("/")}.forEach{(c,rows)->Card(Modifier.fillMaxWidth()){Text("●  "+c+"   "+money(rows.sumOf{-it.amountKopeks}),Modifier.padding(16.dp))}};Button(onClick={dialog=2},modifier=Modifier.fillMaxWidth()){Text("＋ Добавить операцию")};OutlinedButton(onClick={dialog=4},modifier=Modifier.fillMaxWidth()){Text("Сканировать чек")};OutlinedButton(onClick={dialog=5},modifier=Modifier.fillMaxWidth()){Text("Импорт скриншота банка")};Text("Последние операции");tx.take(5).forEach{Text(it.category+" • "+money(it.amountKopeks))}
 }
 1->{Text("История операций",style=MaterialTheme.typography.titleLarge);tx.forEach{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(it.category+" • "+money(it.amountKopeks));Text(it.note)}}}}
 2->{Text("Расходы по категориям",style=MaterialTheme.typography.titleLarge);val sum=expenses.sumOf{-it.amountKopeks};Text("Расходы: "+money(sum));Text("Доходы: "+money(tx.filter{it.amountKopeks>0}.sumOf{it.amountKopeks}));expenses.groupBy{it.category}.forEach{(cat,rows)->val n=rows.sumOf{-it.amountKopeks};Text(cat+" • "+money(n));LinearProgressIndicator(progress={if(sum==0L)0f else n.toFloat()/sum},modifier=Modifier.fillMaxWidth())}}
 3->{OutlinedButton(onClick=onLogout){Text("Выйти из аккаунта / локального режима")};Text("Темы оформления");listOf("Banking Pro","Premium","Minimal Finance","Системная","AMOLED").forEach{s->Row{RadioButton(selected=theme==s,onClick={theme=s;prefs.edit().putString("theme",s).apply()});Text(s,Modifier.padding(12.dp))}};Button(onClick={dialog=3}){Text("Создать категорию / подкатегорию")};categories.groupBy{it.substringBefore("/")}.forEach{(parent,children)->Text("● "+parent,style=MaterialTheme.typography.titleMedium);children.filter{it.contains("/")}.forEach{Text("    "+it.substringAfter("/"))}};Text("Финансовые данные хранятся локально и доступны пользователям этого устройства. Банковские скриншоты импортируются через OCR.")}
 }
 }}}
 if(dialog==4||dialog==5){OfflineImport(dialog==5,accounts,dao,{dialog=0})}
 if(dialog==3){var parent by remember{mutableStateOf("")};var child by remember{mutableStateOf("")};AlertDialog(onDismissRequest={dialog=0},title={Text("Новая категория")},text={Column{OutlinedTextField(parent,{parent=it},label={Text("Категория")});OutlinedTextField(child,{child=it},label={Text("Подкатегория (необязательно)")})}},confirmButton={TextButton(enabled=parent.isNotBlank(),onClick={val item=parent.trim().replace("/","")+(if(child.isBlank())"" else "/"+child.trim().replace("/",""));categories=(categories+item).distinct();prefs.edit().putStringSet("categories",(categories-defaults.toSet()).toSet()).apply();dialog=0}){Text("Добавить")}},dismissButton={TextButton(onClick={dialog=0}){Text("Отмена")}})}
 if(dialog==1||dialog==2){val isAccount=dialog==1;var name by remember{mutableStateOf(receiptNote)};var amount by remember{mutableStateOf(receiptAmount)};LaunchedEffect(Unit){receiptNote="";receiptAmount=""};var income by remember{mutableStateOf(false)};var selected by remember{mutableLongStateOf(accounts.firstOrNull()?.id?:0)};var category by remember{mutableStateOf("Продукты/Супермаркет")};var categorySearch by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest={dialog=0},title={Text(if(isAccount)"Новый счёт" else "Новая операция")},text={Column(Modifier.heightIn(max=(LocalConfiguration.current.screenHeightDp*0.55f).dp).verticalScroll(rememberScrollState())){
 OutlinedTextField(name,{name=it},label={Text(if(isAccount)"Название" else "Комментарий")})
 Text(amount.ifBlank{"0"}+" ₽",style=MaterialTheme.typography.headlineSmall);listOf(listOf("C","%","⌫","÷"),listOf("1","2","3","×"),listOf("4","5","6","−"),listOf("7","8","9","+"),listOf("00","0",",","=")).forEach{keys->Row(Modifier.fillMaxWidth()){keys.forEach{k->TextButton(modifier=Modifier.weight(1f).heightIn(min=56.dp),contentPadding=PaddingValues(0.dp),onClick={amount=when(k){"C"->"";"⌫"->amount.dropLast(1);"="->calculate(amount)?.toPlainString()?:amount;else->if(amount.length<60)amount+k else amount}}){Text(k,style=MaterialTheme.typography.headlineSmall)}}}}
 if(!isAccount){if(accounts.isEmpty())Text("Сначала создайте счёт");accounts.forEach{a->Row{RadioButton(selected==a.id,{selected=a.id});Text(a.name,Modifier.padding(12.dp))}};Row{Text("Доход");Switch(income,{income=it})};OutlinedTextField(categorySearch,{categorySearch=it},label={Text("Поиск категории")},modifier=Modifier.fillMaxWidth(),singleLine=true);Text("Выбрано: "+category);if(categorySearch.isNotBlank()&&categories.none{it.equals(categorySearch.trim(),true)}){OutlinedButton(onClick={val item=categorySearch.trim();categories=(categories+item).distinct();prefs.edit().putStringSet("categories",(categories-defaults.toSet()).toSet()).apply();category=item;categorySearch=""}){Text("＋ Создать категорию")}};categories.filter{it.contains(categorySearch,true)}.sortedByDescending{c->tx.count{it.category==c}}.take(if(categorySearch.isBlank())6 else 30).forEach{c->Row(Modifier.fillMaxWidth().clickable{category=c},verticalAlignment=Alignment.CenterVertically){RadioButton(category==c,{category=c});Text(c,Modifier.padding(12.dp),style=MaterialTheme.typography.bodyLarge)}}}
 }},confirmButton={TextButton(enabled=parse(amount)!=null&&(if(isAccount)name.isNotBlank() else selected!=0L&&(parse(amount)?:0)>0),onClick={val n=parse(amount)?:0;scope.launch{if(isAccount)dao.addAccount(FinanceAccount(name=name.trim(),openingBalanceKopeks=n)) else dao.addTransaction(FinanceTransaction(accountId=selected,amountKopeks=if(income)n else -n,category=category,note=name))};dialog=0}){Text("Сохранить")}},dismissButton={TextButton(onClick={dialog=0}){Text("Отмена")}})
 }
 }
}
private fun calculate(input:String):java.math.BigDecimal? = try {
 val s=input.replace(',','.').replace('×','*').replace('÷','/').replace('−','-')
 var p=0
 val mc=java.math.MathContext.DECIMAL128
 class Parser {
 fun factor():java.math.BigDecimal {var n=base();while(p<s.length&&s[p]=='%'){p++;n=n.movePointLeft(2)};return n}
 fun base():java.math.BigDecimal {
 if(p<s.length && s[p]=='-'){p++;return factor().negate()}
 if(p<s.length && s[p]=='('){p++;val n=expr();require(p<s.length&&s[p++]==')');return n}
 val start=p;while(p<s.length&&(s[p].isDigit()||s[p]=='.'))p++
 require(p>start);return s.substring(start,p).toBigDecimal()
 }
 fun term():java.math.BigDecimal {var n=factor();while(p<s.length&&(s[p]=='*'||s[p]=='/')){val op=s[p++];val b=factor();n=if(op=='*')n.multiply(b,mc) else n.divide(b,mc)};return n}
 fun expr():java.math.BigDecimal {var n=term();while(p<s.length&&(s[p]=='+'||s[p]=='-')){val op=s[p++];val b=term();n=if(op=='+')n.add(b,mc) else n.subtract(b,mc)};return n}
 }
 val n=Parser().expr();require(p==s.length);n.stripTrailingZeros()
 }catch(e:Exception){null}
