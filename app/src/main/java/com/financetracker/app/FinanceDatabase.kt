package com.financetracker.app
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
@Entity(tableName="accounts")
data class FinanceAccount(@PrimaryKey(autoGenerate=true) val id:Long=0,val name:String,val openingBalanceKopeks:Long=0)
@Entity(tableName="transactions",indices=[Index("accountId")])
data class FinanceTransaction(@PrimaryKey(autoGenerate=true) val id:Long=0,val accountId:Long,val amountKopeks:Long,val category:String,val note:String,val timestamp:Long=System.currentTimeMillis())
@Dao interface FinanceDao {
 @Query("SELECT * FROM accounts ORDER BY id") fun accounts():Flow<List<FinanceAccount>>
 @Query("SELECT * FROM transactions ORDER BY timestamp DESC") fun transactions():Flow<List<FinanceTransaction>>
 @Insert suspend fun addAccount(account:FinanceAccount)
 @Insert suspend fun addTransaction(transaction:FinanceTransaction)
}
@Database(entities=[FinanceAccount::class,FinanceTransaction::class],version=1,exportSchema=false)
abstract class FinanceDatabase:RoomDatabase(){
 abstract fun dao():FinanceDao
 companion object {
 @Volatile private var instance:FinanceDatabase?=null
 fun get(context:Context):FinanceDatabase=instance ?: synchronized(this){instance ?: Room.databaseBuilder(context.applicationContext,FinanceDatabase::class.java,"finances.db").build().also{instance=it}}
 }
}