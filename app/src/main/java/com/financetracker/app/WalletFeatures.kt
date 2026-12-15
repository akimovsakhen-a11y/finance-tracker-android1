package com.financetracker.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.OutputStreamWriter
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.text.NumberFormat

internal fun walletMoney(n:Long):String = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("ru-RU")).format(n/100.0)
internal fun parseRubles(s:String):Long? = s.trim().replace(",",".").toBigDecimalOrNull()
 ?.takeIf{it>=java.math.BigDecimal.ZERO}
 ?.let{runCatching{it.setScale(2,java.math.RoundingMode.HALF_UP).movePointRight(2).longValueExact()}.getOrNull()}
internal fun csvEscape(s:String):String = "\""+s.replace("\"","\"\"")+"\""
private val csvDate = DateTimeFormatter.ISO_LOCAL_DATE
private fun csvRow(vararg cells:String):String = cells.joinToString(";"){csvEscape(it)}
internal fun csvFields(line:String):List<String>{
 val fields=mutableListOf<String>();val out=StringBuilder();var quoted=false;var i=0
 while(i<line.length){val c=line[i];when {
 c=='\"' && quoted && i+1<line.length && line[i+1]=='\"'->{out.append('\"');i++}
 c=='\"' -> quoted=!quoted
 c==';' && !quoted -> {fields.add(out.toString());out.clear()}
 else -> out.append(c)
 };i++}
 require(!quoted){"Незакрытые кавычки"};fields.add(out.toString());return fields
}
internal fun exportWalletCsv(context:Context,uri:Uri,accounts:List<FinanceAccount>,tx:List<FinanceTransaction>,debts:List<FinanceDebt>){
 context.contentResolver.openOutputStream(uri)?.use{stream->
 OutputStreamWriter(stream,Charsets.UTF_8).use{writer->
 writer.write("\uFEFF")
 writer.write(csvRow("type","account","amount_rub","category","note","date","photo_uri","person","direction","repaid")+"\n")
 accounts.forEach{writer.write(csvRow("account",it.name,java.math.BigDecimal.valueOf(it.openingBalanceKopeks,2).toPlainString(),"","","","","","","")+"\n")}
 tx.forEach{t->val account=accounts.firstOrNull{it.id==t.accountId}?.name?:"";
 val date=Instant.ofEpochMilli(t.timestamp).atZone(ZoneId.systemDefault()).toLocalDate().format(csvDate)
 writer.write(csvRow("transaction",account,java.math.BigDecimal.valueOf(t.amountKopeks,2).toPlainString(),t.category,t.note,date,t.photoUri,"","","")+"\n")}
 debts.forEach{d->writer.write(csvRow("debt","",java.math.BigDecimal.valueOf(d.amountKopeks,2).toPlainString(),"",d.note,"","",d.person,d.direction,d.repaid.toString())+"\n")}
 }
 }?:error("Не удалось открыть файл")
}
internal suspend fun importWalletCsv(context:Context,uri:Uri,dao:FinanceDao,existing:List<FinanceAccount>):Int{
 val reader=context.contentResolver.openInputStream(uri)?.let{BufferedReader(InputStreamReader(it,Charsets.UTF_8))}?:error("Не удалось открыть файл")
 val rows=reader.use{it.readLines()}
 require(rows.isNotEmpty()){"Файл пуст"}
 val header=csvFields(rows.first().trimStart('\uFEFF'))
 require(header==listOf("type","account","amount_rub","category","note","date","photo_uri","person","direction","repaid")){"Неверный формат экспорта кошелька"}
 require(rows.size<=10001){"Слишком большой файл"}
 var imported=0;val ids=existing.associate{it.name to it.id}.toMutableMap()
 rows.drop(1).filter{it.isNotBlank()}.forEach { line->
 val x=csvFields(line);require(x.size==10){"Неверное количество столбцов"}
 val amount=x[2].toBigDecimalOrNull()?.setScale(2,java.math.RoundingMode.HALF_UP)?.movePointRight(2)?.longValueExact()?:error("Некорректная сумма")
 when(x[0]){
 "account"->{require(amount>=0&&x[1].isNotBlank());if(x[1] !in ids){ids[x[1]]=dao.addAccount(FinanceAccount(name=x[1],openingBalanceKopeks=amount))};imported++}
 "transaction"->{val id=ids[x[1]]?:dao.addAccount(FinanceAccount(name=x[1].ifBlank{"Кошелёк"})).also{ids[x[1]]=it}
 val stamp=runCatching{java.time.LocalDate.parse(x[5],csvDate).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()}.getOrDefault(System.currentTimeMillis())
 dao.addTransaction(FinanceTransaction(accountId=id,amountKopeks=amount,category=x[3],note=x[4],timestamp=stamp,photoUri=""));imported++}
 "debt"->{require(amount>=0&&x[7].isNotBlank()&&x[8] in listOf("owed_to_me","i_owe"))
 dao.addDebt(FinanceDebt(person=x[7],amountKopeks=amount,direction=x[8],note=x[4],repaid=x[9].toBoolean()));imported++}
 else->error("Неизвестный тип записи")
 }
 }
 return imported
}

@Composable fun WalletTools(dao:FinanceDao,accounts:List<FinanceAccount>,tx:List<FinanceTransaction>,debts:List<FinanceDebt>){
 val context=androidx.compose.ui.platform.LocalContext.current
 val scope=rememberCoroutineScope()
 var message by remember{mutableStateOf("")}
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->
 if(uri!=null)scope.launch {message=runCatching{exportWalletCsv(context,uri,accounts,tx,debts);"Экспорт готов: откройте CSV в Excel"}.getOrElse{"Ошибка экспорта: "+it.message}}
 }
 val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
 if(uri!=null)scope.launch{message=runCatching{"Импортировано: "+importWalletCsv(context,uri,dao,accounts)}.getOrElse{"Ошибка импорта: "+it.message}}
 }
 Text("Импорт и экспорт",style=MaterialTheme.typography.titleLarge)
 Text("CSV (UTF-8) открывается в Excel. При импорте записи добавляются; повторный импорт создаст дубликаты. Фото в CSV не переносятся.")
 Button(onClick={export.launch("wallet-export.csv")},modifier=Modifier.fillMaxWidth()){Text("Выгрузить в Excel (CSV)")}
 OutlinedButton(onClick={import.launch(arrayOf("text/*","text/csv","application/csv"))},modifier=Modifier.fillMaxWidth()){Text("Загрузить из Excel (CSV)")}
 if(message.isNotEmpty())Text(message)
}

@Composable fun DebtScreen(dao:FinanceDao,debts:List<FinanceDebt>){
 val scope=rememberCoroutineScope()
 var add by remember{mutableStateOf(false)}
 Text("Долги",style=MaterialTheme.typography.headlineSmall)
 val owed=debts.filter{!it.repaid&&it.direction=="owed_to_me"}.sumOf{it.amountKopeks}
 val own=debts.filter{!it.repaid&&it.direction=="i_owe"}.sumOf{it.amountKopeks}
 Text("Мне должны: "+walletMoney(owed));Text("Я должен: "+walletMoney(own))
 Button(onClick={add=true},modifier=Modifier.fillMaxWidth()){Text("＋ Новый долг")}
 debts.forEach{d->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp)){
 Text(d.person,style=MaterialTheme.typography.titleMedium)
 Text((if(d.direction=="i_owe")"Я должен · " else "Мне должны · ")+walletMoney(d.amountKopeks))
 if(d.note.isNotBlank())Text(d.note)
 Text(if(d.repaid)"Закрыт" else "Не погашен")
 if(!d.repaid)TextButton(onClick={scope.launch{dao.updateDebt(d.copy(repaid=true))}}){Text("Отметить погашенным")}
 }}}
 if(add){var person by remember{mutableStateOf("")};var amount by remember{mutableStateOf("")};var note by remember{mutableStateOf("")};var mine by remember{mutableStateOf(false)}
 AlertDialog(onDismissRequest={add=false},title={Text("Новый долг")},text={Column{
 OutlinedTextField(person,{person=it},label={Text("Кто?")})
 OutlinedTextField(amount,{amount=it},label={Text("Сумма в рублях")})
 OutlinedTextField(note,{note=it},label={Text("Заметка")})
 Row{Text("Я должен");Switch(mine,{mine=it})}
 }},confirmButton={TextButton(enabled=person.isNotBlank()&&(parseRubles(amount)?:0)>0,onClick={
 val n=parseRubles(amount)?:0;scope.launch{dao.addDebt(FinanceDebt(person=person.trim(),amountKopeks=n,direction=if(mine)"i_owe" else "owed_to_me",note=note))};add=false
 }){Text("Сохранить")}},dismissButton={TextButton(onClick={add=false}){Text("Отмена")}})
 }
}

@Composable fun CategoryAnalytics(expenses:List<FinanceTransaction>){
 val grouped=expenses.groupBy{categoryLevels(it.category).firstOrNull()?:"Прочее"}
 val total=expenses.sumOf{-it.amountKopeks}.coerceAtLeast(0)
 var expanded by remember{mutableStateOf<String?>(null)}
 Text("Расходы по категориям",style=MaterialTheme.typography.headlineSmall)
 Text("Всего: "+walletMoney(total))
 grouped.entries.sortedByDescending{it.value.sumOf{v->-v.amountKopeks}}.forEach{(category,items)->
 val amount=items.sumOf{-it.amountKopeks}
 Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
 TextButton(onClick={expanded=if(expanded==category)null else category}){Text(category+"  ·  "+walletMoney(amount)+"  "+if(expanded==category)"⌃" else "⌄")}
 LinearProgressIndicator(progress={if(total==0L)0f else (amount.toFloat()/total).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
 if(expanded==category){items.groupBy{categoryLevels(it.category).drop(1).firstOrNull()?:"Без подкатегории"}
 .forEach{(sub,records)->val subamount=records.sumOf{-it.amountKopeks}
 Text("  "+sub+" · "+walletMoney(subamount))
 records.groupBy{categoryLevels(it.category).drop(2).joinToString(" / ").ifBlank{"Прочее"}}.forEach{(leaf,leafTx)->Text("    "+leaf+" · "+walletMoney(leafTx.sumOf{-it.amountKopeks}))}
 }}
 }}
 }
}
