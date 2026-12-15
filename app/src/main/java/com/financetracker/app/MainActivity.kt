package com.financetracker.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.*
import java.text.NumberFormat
import java.util.Locale
class MainActivity:ComponentActivity(){override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{FinanceApp()}}}
private fun money(n:Long)=NumberFormat.getCurrencyInstance(Locale.forLanguageTag("ru-RU")).format(n/100.0)
private fun parse(s:String):Long?=try{s.replace(',','.').toBigDecimal().movePointRight(2).longValueExact().takeIf{it>=0 && it<=99999999999999L}}catch(e:Exception){null}
@Composable fun FinanceApp(){
 val context=LocalContext.current
 val dao=remember{FinanceDatabase.get(context).dao()}
 val accounts by dao.accounts().collectAsState(emptyList())
 val tx by dao.transactions().collectAsState(emptyList())
 val scope=rememberCoroutineScope()
 val prefs=remember{context.getSharedPreferences("ui",0)}
 var theme by remember{mutableStateOf(prefs.getString("theme","Системная")?:"Системная")}
 var tab by remember{mutableIntStateOf(0)}
 var dialog by remember{mutableIntStateOf(0)}
 val dark=theme=="Тёмная"||theme=="AMOLED"||(theme=="Системная"&&isSystemInDarkTheme())
 val accent=when(theme){"Синяя"->Color(0xFF1769AA);"Зелёная"->Color(0xFF227A51);else->Color(0xFF6750A4)}
 val scheme=if(theme=="AMOLED")darkColorScheme(background=Color.Black,surface=Color.Black) else if(dark)darkColorScheme() else lightColorScheme(primary=accent)
 val total=accounts.sumOf{it.openingBalanceKopeks}+tx.sumOf{it.amountKopeks}
 val expenses=tx.filter{it.amountKopeks<0}
 val today=expenses.filter{Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()==LocalDate.now()}.sumOf{-it.amountKopeks}
 MaterialTheme(colorScheme=scheme){
 Scaffold(topBar={Surface{Text("Учёт финансов",Modifier.padding(20.dp),style=MaterialTheme.typography.headlineSmall)}},bottomBar={NavigationBar{listOf("Главная","Операции","Аналитика","Настройки").forEachIndexed{i,s->NavigationBarItem(selected=tab==i,onClick={tab=i},icon={Text(listOf("⌂","≡","◉","⚙")[i])},label={Text(s)})}}},floatingActionButton={if(tab<2)FloatingActionButton(onClick={dialog=2}){Text("+")}}){p->
 Column(Modifier.fillMaxSize().padding(p).verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 when(tab){
 0->{Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){Column(Modifier.padding(24.dp)){Text("Общий баланс");Text(money(total),style=MaterialTheme.typography.headlineLarge);Text("Потрачено сегодня: "+money(today))}}
 Text("Мои счета",style=MaterialTheme.typography.titleLarge)
 accounts.forEach{a->Card(Modifier.fillMaxWidth()){Text(a.name+" • "+money(a.openingBalanceKopeks+tx.filter{it.accountId==a.id}.sumOf{it.amountKopeks}),Modifier.padding(16.dp))}}
 OutlinedButton(onClick={dialog=1}){Text("Добавить счёт")}
 Text("Последние операции");tx.take(5).forEach{Text(it.category+" • "+money(it.amountKopeks))}
 }
 1->{Text("История операций",style=MaterialTheme.typography.titleLarge);tx.forEach{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(it.category+" • "+money(it.amountKopeks));Text(it.note)}}}}
 2->{Text("Расходы по категориям",style=MaterialTheme.typography.titleLarge);val sum=expenses.sumOf{-it.amountKopeks};Text("Расходы: "+money(sum));Text("Доходы: "+money(tx.filter{it.amountKopeks>0}.sumOf{it.amountKopeks}));expenses.groupBy{it.category}.forEach{(cat,rows)->val n=rows.sumOf{-it.amountKopeks};Text(cat+" • "+money(n));LinearProgressIndicator(progress={if(sum==0L)0f else n.toFloat()/sum},modifier=Modifier.fillMaxWidth())}}
 3->{Text("Темы оформления");listOf("Системная","Светлая","Тёмная","AMOLED","Синяя","Зелёная").forEach{s->Row{RadioButton(selected=theme==s,onClick={theme=s;prefs.edit().putString("theme",s).apply()});Text(s,Modifier.padding(12.dp))}};Text("Сбер, Т-Банк, ВТБ: интеграции пока недоступны. Данные хранятся локально. Админ-панель требует защищённого сервера.")}
 }
 }}
 if(dialog!=0){val isAccount=dialog==1;var name by remember{mutableStateOf("")};var amount by remember{mutableStateOf("")};var income by remember{mutableStateOf(false)};var selected by remember{mutableLongStateOf(accounts.firstOrNull()?.id?:0)};var category by remember{mutableStateOf("Продукты")}
 AlertDialog(onDismissRequest={dialog=0},title={Text(if(isAccount)"Новый счёт" else "Новая операция")},text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())){
 OutlinedTextField(name,{name=it},label={Text(if(isAccount)"Название" else "Комментарий")})
 OutlinedTextField(amount,{amount=it},label={Text("Сумма, ₽")})
 if(!isAccount){if(accounts.isEmpty())Text("Сначала создайте счёт");accounts.forEach{a->Row{RadioButton(selected==a.id,{selected=a.id});Text(a.name,Modifier.padding(12.dp))}};Row{Text("Доход");Switch(income,{income=it})};listOf("Продукты","Транспорт","Кафе","Жильё","Здоровье","Покупки","Развлечения","Зарплата","Перевод","Прочее").forEach{c->Row{RadioButton(category==c,{category=c});Text(c,Modifier.padding(12.dp))}}}
 }},confirmButton={TextButton(enabled=parse(amount)!=null&&(if(isAccount)name.isNotBlank() else selected!=0L&&(parse(amount)?:0)>0),onClick={val n=parse(amount)?:0;scope.launch{if(isAccount)dao.addAccount(FinanceAccount(name=name.trim(),openingBalanceKopeks=n)) else dao.addTransaction(FinanceTransaction(accountId=selected,amountKopeks=if(income)n else -n,category=category,note=name))};dialog=0}){Text("Сохранить")}},dismissButton={TextButton(onClick={dialog=0}){Text("Отмена")}})
 }
 }
}