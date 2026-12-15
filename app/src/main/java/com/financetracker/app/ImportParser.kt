package com.financetracker.app
import java.time.*
import java.util.Locale
data class ImportRow(val note:String,val amount:Long,val date:Long)
fun importKey(amount:Long,note:String,date:Long)= "$amount|"+note.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ")+"|"+Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault()).toLocalDate()
fun importCategory(note:String):String {val n=note.lowercase(Locale.ROOT);return when {listOf("пятёрочка","пятерочка","магнит","перекрёсток","продукты").any{it in n}->"Продукты/Супермаркет";"аптек" in n->"Здоровье/Аптеки";"такси" in n->"Транспорт/Такси";"зарплат" in n->"Зарплата";else->"Прочее"}}
fun parseImport(text:String,bank:Boolean,now:Long=System.currentTimeMillis()):List<ImportRow>{
 val re=Regex("""([+−-]?)\s*(\d[\d \u00a0]*[.,]\d{2})\s*(?:₽|руб\.?|RUB)?\s*$""",RegexOption.IGNORE_CASE)
 val lines=text.lines().map{it.trim()}.filter{it.isNotBlank()}
 if(!bank){val line=lines.lastOrNull{Regex("итого|итог|total",RegexOption.IGNORE_CASE).containsMatchIn(it)}?:return emptyList();val m=re.find(line)?:return emptyList();val v=minor(m.groupValues[2])?:return emptyList();return listOf(ImportRow(lines.first(),-v,now))}
 return lines.mapNotNull{line->val m=re.find(line)?:return@mapNotNull null;val label=line.substring(0,m.range.first).trim();if(label.isBlank()||Regex("баланс|остаток|итого",RegexOption.IGNORE_CASE).containsMatchIn(label))return@mapNotNull null;val v=minor(m.groupValues[2])?:return@mapNotNull null;ImportRow(label,if(m.groupValues[1]=="+")v else -v,now)}
}
private fun minor(s:String)=runCatching{s.replace(" ","").replace("\u00a0","").replace(',','.').toBigDecimal().movePointRight(2).longValueExact().takeIf{it>0&&it<100000000000000L}}.getOrNull()
