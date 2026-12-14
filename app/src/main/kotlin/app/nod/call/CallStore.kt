package app.nod.call

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow

// Numbers are stored normalized; null means the caller hid it.
@Entity(tableName = "calls", indices = [Index("number")])
data class CallRecord(
    val number: String?,
    val at: Long,
    val verdict: Verdict,
    val handling: Handling,
    val firstCall: Boolean,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

@Entity(tableName = "tags")
data class TaggedNumber(@PrimaryKey val number: String, val tag: Tag, val at: Long)

// Tags waiting to be sent, for users who chose to help others. No tag means the user took it back.
@Entity(tableName = "outbox")
data class SharedTag(@PrimaryKey val number: String, val tag: Tag?, val at: Long)

@Dao
interface CallStore {
    @Query("SELECT * FROM calls ORDER BY at DESC")
    fun all(): Flow<List<CallRecord>>

    @Query("SELECT * FROM calls WHERE number = :number ORDER BY at DESC")
    fun from(number: String): Flow<List<CallRecord>>

    @Query("SELECT MAX(at) FROM calls WHERE number = :number")
    suspend fun lastCallAt(number: String): Long?

    @Query("SELECT * FROM calls WHERE number = :number ORDER BY at DESC LIMIT 1")
    suspend fun latest(number: String): CallRecord?

    @Query("SELECT * FROM calls WHERE at = :at AND number IS :number LIMIT 1")
    fun checked(at: Long, number: String?): Flow<CallRecord?>

    @Query("SELECT * FROM tags")
    fun tags(): Flow<List<TaggedNumber>>

    @Query("SELECT * FROM tags WHERE number = :number")
    suspend fun tagOf(number: String): TaggedNumber?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun tag(tagged: TaggedNumber)

    @Query("DELETE FROM tags WHERE number = :number")
    suspend fun untag(number: String)

    @Insert
    suspend fun add(vararg calls: CallRecord)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun share(tag: SharedTag)

    @Query("SELECT * FROM outbox ORDER BY tag IS NOT NULL, at, number LIMIT :count")
    suspend fun toShare(count: Int): List<SharedTag>

    // Removes only what was sent: a tag changed during the upload has another time and stays.
    @Query("DELETE FROM outbox WHERE number = :number AND at = :at")
    suspend fun unshare(number: String, at: Long)

    suspend fun shared(tags: List<SharedTag>) = tags.forEach { unshare(it.number, it.at) }

    @Query("DELETE FROM outbox")
    suspend fun shareNothing()
}

@Database(entities = [CallRecord::class, TaggedNumber::class, SharedTag::class], version = 2, exportSchema = false)
abstract class NodDatabase : RoomDatabase() {
    abstract fun calls(): CallStore
}

val AddOutbox = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS outbox (number TEXT NOT NULL, tag TEXT, at INTEGER NOT NULL, PRIMARY KEY(number))")
    }
}
