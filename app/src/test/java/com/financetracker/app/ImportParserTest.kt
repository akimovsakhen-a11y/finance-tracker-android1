package com.financetracker.app
import org.junit.Test
import org.junit.Assert.*
class ImportParserTest {
 @Test fun bank(){val rows=parseImport("Баланс 5000,00\nМагнит − 125,50\nЗарплата + 1000,00",true,0);assertEquals(2,rows.size);assertEquals(-12550L,rows[0].amount);assertEquals(100000L,rows[1].amount)}
 @Test fun receipt(){assertEquals(-12345L,parseImport("Магазин\nИТОГО 123,45",false,0).single().amount)}
 @Test fun duplicate(){assertEquals(importKey(-100," Магнит ",0),importKey(-100,"магнит",0))}
}
