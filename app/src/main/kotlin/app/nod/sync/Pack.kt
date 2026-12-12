package app.nod.sync

import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

// A file from Nod's server: a signature line, a header line, then the body. See server/src/pack.rs.
class Pack private constructor(val version: Long, val body: ByteArray) {
    companion object {
        // Null means the file isn't exactly what the server signed for this purpose, so nothing in it is used.
        fun open(bytes: ByteArray, kind: String, key: String): Pack? = runCatching {
            val first = bytes.indexOf('\n'.code.toByte())
            val rest = bytes.copyOfRange(first + 1, bytes.size)
            val publicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key)))
            val genuine = Signature.getInstance("SHA256withECDSA").run {
                initVerify(publicKey)
                update(rest)
                verify(Base64.getDecoder().decode(bytes.copyOf(first)))
            }
            val second = rest.indexOf('\n'.code.toByte())
            val header = JSONObject(String(rest, 0, second))
            if (genuine && header.getString("kind") == kind) Pack(header.getLong("version"), rest.copyOfRange(second + 1, rest.size)) else null
        }.getOrNull()
    }
}
