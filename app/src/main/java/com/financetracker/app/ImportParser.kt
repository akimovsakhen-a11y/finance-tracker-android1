package com.financetracker.app
import java.time.*
import java.util.Locale
data class ImportRow(val note:String,val amount:Long,val date:Long)
fun importKey(amount:Long,note:String,date:Long)= "$amount|"+note.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ")+"|"+Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault()).toLocalDate()
fun importCategory(note:String):String {val n=note.lowercase(Locale.ROOT);return when {"помидор" in n||"огур" in n||"томат" in n||"картоф" in n->"Продукты/Овощи";"молок" in n||"кефир" in n||"творог" in n->"Продукты/Молочные продукты";"тетрад" in n||"учеб" in n||"курс" in n->"Образование/Учёба";"шампун" in n||"мыло" in n->"Красота и уход";listOf("пятёрочка","пятерочка","магнит","перекрёсток","продукты").any{it in n}->"Продукты/Супермаркет";"аптек" in n->"Здоровье/Аптеки";"такси" in n->"Транспорт/Такси";"зарплат" in n->"Зарплата";else->"Прочее"}}
fun parseImport(text:String,bank:Boolean,now:Long=System.currentTimeMillis()):List<ImportRow>{
 val re=Regex("""([+−-]?)\s*(\d[\d \u00a0]*[.,]\d{2})\s*(?:₽|руб\.?|RUB)?\s*$""",RegexOption.IGNORE_CASE)
 val lines=text.lines().map{it.trim()}.filter{it.isNotBlank()}
 if(!bank){val line=lines.lastOrNull{Regex("итого|итог|total",RegexOption.IGNORE_CASE).containsMatchIn(it)}?:return emptyList();val m=re.find(line)?:return emptyList();val v=minor(m.groupValues[2])?:return emptyList();return listOf(ImportRow(lines.first(),-v,now))}
 return lines.mapNotNull{line->val m=re.find(line)?:return@mapNotNull null;val label=line.substring(0,m.range.first).trim();if(label.isBlank()||Regex("баланс|остаток|итого",RegexOption.IGNORE_CASE).containsMatchIn(label))return@mapNotNull null;val v=minor(m.groupValues[2])?:return@mapNotNull null;ImportRow(label,if(m.groupValues[1]=="+")v else -v,now)}
}
private fun minor(s:String)=runCatching{s.replace(" ","").replace("\u00a0","").replace(',','.').toBigDecimal().movePointRight(2).longValueExact().takeIf{it>0&&it<100000000000000L}}.getOrNull()

fun receiptItems(text:String,now:Long=System.currentTimeMillis()):List<ImportRow>{
 val total=parseImport(text,false,now).firstOrNull()?:return emptyList()
 val candidates=parseImport(text,true,now).filter{it.amount<0 && !Regex("итог|сумма|налич|безнал|ндс|скид|оплат|сдача|касс|фиск|total|tax",RegexOption.IGNORE_CASE).containsMatchIn(it.note)}
 return if(candidates.isNotEmpty()&&candidates.sumOf{it.amount}==total.amount)candidates else listOf(total)
}
fun fiscalQrRow(raw:String):ImportRow?=runCatching{
 val fields=raw.split("&").mapNotNull{val a=it.split("=",limit=2);if(a.size==2)a[0] to a[1] else null}.toMap()
 require(listOf("t","s","fn","i","fp","n").all{!fields[it].isNullOrBlank()})
 require(fields["n"]=="1")
 val date=LocalDateTime.parse(fields.getValue("t"),java.time.format.DateTimeFormatter.ofPattern(if(fields.getValue("t").length==13)"yyyyMMdd'T'HHmm" else "yyyyMMdd'T'HHmmss")).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
 ImportRow("Чек ФН "+fields.getValue("fn")+" ФД "+fields.getValue("i"),-(minor(fields.getValue("s"))?:error("sum")),date)
}.getOrNull()
