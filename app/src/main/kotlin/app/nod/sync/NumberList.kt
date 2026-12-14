package app.nod.sync

import java.io.File
import java.io.RandomAccessFile

// The server's list of reported numbers: sorted, eight bytes each. A lookup reads about twenty of them straight from disk,
// so the list takes no memory and no time to load, even when a call has just woken Nod up.
class NumberList(private val file: File) {
    val available get() = file.isFile

    operator fun contains(number: String): Boolean {
        val wanted = full(number) ?: return false
        if (!file.exists()) return false
        return RandomAccessFile(file, "r").use { list ->
            var low = 0L
            var high = list.length() / 8 - 1
            while (low <= high) {
                val middle = (low + high) / 2
                list.seek(middle * 8)
                val found = list.readLong()
                if (found == wanted) return true
                if (found < wanted) low = middle + 1 else high = middle - 1
            }
            false
        }
    }

    // Written aside and then swapped in, so a call during an update sees the old list or the new one, never half of each.
    fun replace(body: ByteArray) {
        val fresh = File(file.path + ".new")
        fresh.writeBytes(body)
        check(fresh.renameTo(file))
    }

    // The server stores full international digits, while the app leaves out +91.
    private fun full(number: String) = (if (number.startsWith("+")) number.drop(1) else "91$number").toLongOrNull()
}
