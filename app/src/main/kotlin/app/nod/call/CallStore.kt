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

    @Query("SELECT * FROM tags")
    fun tags(): Flow<List<TaggedNumber>>

    @Query("SELECT * FROM tags WHERE number = :number")
    suspend fun tagOf(number: String): TaggedNumber?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun tag(tagged: TaggedNumber)

    @Query("DELETE FROM tags WHERE number = :number")
    suspend fun untag(number: String)

    @Insert
    suspend fun add(call: CallRecord)
}

@Database(entities = [CallRecord::class, TaggedNumber::class], version = 1, exportSchema = false)
abstract class NodDatabase : RoomDatabase() {
    abstract fun calls(): CallStore
}
