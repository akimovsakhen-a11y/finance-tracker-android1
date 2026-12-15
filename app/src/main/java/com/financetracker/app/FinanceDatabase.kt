package com.financetracker.app
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName="accounts")
data class FinanceAccount(@PrimaryKey(autoGenerate=true) val id:Long=0,val name:String,val openingBalanceKopeks:Long=0)

@Entity(tableName="transactions",indices=[Index("accountId")])
data class FinanceTransaction(@PrimaryKey(autoGenerate=true) val id:Long=0,val accountId:Long,val amountKopeks:Long,val category:String,val note:String,val timestamp:Long=System.currentTimeMillis(),val photoUri:String="")

@Entity(tableName="debts")
data class FinanceDebt(@PrimaryKey(autoGenerate=true) val id:Long=0,val person:String,val amountKopeks:Long,val direction:String,val note:String="",val repaid:Boolean=false,val timestamp:Long=System.currentTimeMillis())

@Dao interface FinanceDao {
 @Query("SELECT * FROM accounts ORDER BY id") fun accounts():Flow<List<FinanceAccount>>
 @Query("SELECT * FROM transactions ORDER BY timestamp DESC") fun transactions():Flow<List<FinanceTransaction>>
 @Query("SELECT * FROM debts ORDER BY repaid ASC, timestamp DESC") fun debts():Flow<List<FinanceDebt>>
 @Insert suspend fun addAccount(account:FinanceAccount):Long
 @Insert suspend fun addTransaction(transaction:FinanceTransaction):Long
 @Insert suspend fun addDebt(debt:FinanceDebt):Long
 @Update suspend fun updateDebt(debt:FinanceDebt)
 @Query("DELETE FROM transactions WHERE id=:id") suspend fun deleteTransaction(id:Long)
}

@Database(entities=[FinanceAccount::class,FinanceTransaction::class,FinanceDebt::class],version=2,exportSchema=false)
abstract class FinanceDatabase:RoomDatabase(){
 abstract fun dao():FinanceDao
 companion object {
 @Volatile private var instance:FinanceDatabase?=null
 fun get(context:Context):FinanceDatabase=instance ?: synchronized(this){
 instance ?: Room.databaseBuilder(context.applicationContext,FinanceDatabase::class.java,"finances.db")
 .addMigrations(object:androidx.room.migration.Migration(1,2){
 override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
 db.execSQL("ALTER TABLE transactions ADD COLUMN photoUri TEXT NOT NULL DEFAULT ''")
 db.execSQL("CREATE TABLE IF NOT EXISTS debts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, person TEXT NOT NULL, amountKopeks INTEGER NOT NULL, direction TEXT NOT NULL, note TEXT NOT NULL, repaid INTEGER NOT NULL, timestamp INTEGER NOT NULL)")
 }
 }).build().also{instance=it}
 }
 }
}