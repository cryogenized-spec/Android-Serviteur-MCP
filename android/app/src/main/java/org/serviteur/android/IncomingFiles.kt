package org.serviteur.android

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.UUID

/** Stage an incoming document privately; only the local document picker can choose its destination. */
class IncomingFiles(private val context: Context) {
    companion object {
        val names = listOf("file_receive_begin", "file_receive_chunk", "file_receive_finish", "file_receive_status", "file_receive_cancel")
        private const val MAX_BYTES = 128L * 1024 * 1024
        private const val CHUNK_BYTES = 65536
        private data class Transfer(val id: String, val name: String, val mime: String, val size: Long, val sha256: String, val file: File, var complete: Boolean = false, var busy: String? = null)
        private var current: Transfer? = null
        private fun digest(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val b = ByteArray(65536)
                while (true) { val n = input.read(b); if (n < 0) break; md.update(b, 0, n) }
            }
            return md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        }
        @Synchronized fun reset() {
            current?.file?.delete()
            current = null
        }
        @Synchronized fun pendingExport(): Triple<String, String, String>? {
            val t = current ?: return null
            if (!t.complete || t.busy != null || !SessionService.active) return null
            return Triple(t.id, t.name, t.mime)
        }
        private fun checkCurrent(t: Transfer) {
            synchronized(Companion) { check(SessionService.active && current === t) { "Transfer no longer active" } }
        }
        // Keep provider I/O outside the monitor: Android lifecycle callbacks must not wait for a cloud provider.
        fun save(context: Context, id: String, destination: Uri): String {
            val t = synchronized(Companion) {
                val selected = current ?: error("No incoming file")
                check(SessionService.active && selected.complete && selected.busy == null && selected.id == id && destination.scheme == "content")
                selected.busy = "saving"
                selected
            }
            var saved = false
            try {
                val resolver = context.contentResolver
                resolver.openOutputStream(destination, "wt")?.use { out ->
                    t.file.inputStream().use { input ->
                        val buffer = ByteArray(CHUNK_BYTES)
                        while (true) {
                            checkCurrent(t)
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                } ?: error("Unable to write document")
                checkCurrent(t)
                val destinationHash = try {
                    resolver.openInputStream(destination)?.use { input ->
                        val md = MessageDigest.getInstance("SHA-256")
                        val buffer = ByteArray(CHUNK_BYTES)
                        var count = 0L
                        while (true) {
                            checkCurrent(t)
                            val n = input.read(buffer)
                            if (n < 0) break
                            count += n
                            check(count <= t.size) { "Destination is larger than source" }
                            md.update(buffer, 0, n)
                        }
                        check(count == t.size) { "Destination length mismatch" }
                        md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                    }
                } catch (_: SecurityException) { null }
                  catch (_: java.io.FileNotFoundException) { null }
                checkCurrent(t)
                check(destinationHash == null || destinationHash == t.sha256) { "Destination checksum mismatch" }
                saved = true
                return if (destinationHash == null) "written_unverified" else "verified"
            } finally {
                synchronized(Companion) {
                    if (current === t) {
                        t.busy = null
                        if (saved) reset()
                    }
                }
            }
        }
        @Synchronized fun cleanStale(context: Context) {
            if (current == null) File(context.cacheDir, "incoming").listFiles()?.forEach { if (it.isFile) it.delete() }
        }
        private fun status(): JSONObject {
            val t = current ?: return JSONObject().put("state", "idle")
            return JSONObject().put("state", t.busy ?: if (t.complete) "verified_awaiting_local_save" else "receiving")
                .put("transferId", t.id).put("name", t.name).put("mimeType", t.mime)
                .put("totalBytes", t.size).put("receivedBytes", t.file.length())
        }
    }

    private fun finish(args: JSONObject): JSONObject {
        require(args.length() == 1 && args.opt("transferId") is String)
        val t = synchronized(Companion) {
            check(SessionService.active)
            val selected = current ?: error("No active transfer")
            check(selected.id == args.getString("transferId") && selected.file.length() == selected.size && selected.busy == null)
            if (selected.complete) return status()
            selected.busy = "verifying"
            selected
        }
        try {
            val hash = digest(t.file)
            return synchronized(Companion) {
                checkCurrent(t)
                check(hash == t.sha256) { "Checksum mismatch" }
                t.complete = true
                t.busy = null
                status()
            }
        } finally {
            synchronized(Companion) { if (current === t) t.busy = null }
        }
    }

    fun execute(tool: String, args: JSONObject): JSONObject {
        if (tool == "file_receive_finish") return finish(args)
        return synchronized(Companion) {
        check(SessionService.active)
        when (tool) {
            "file_receive_status" -> { require(args.length() == 0); status() }
            "file_receive_begin" -> {
                require(args.length() == 4 && args.opt("name") is String && args.opt("mimeType") is String && args.opt("totalBytes") is Number && args.opt("sha256") is String)
                val name = args.getString("name")
                val mime = args.getString("mimeType")
                val size = args.getLong("totalBytes")
                val hash = args.getString("sha256")
                require(name.isNotBlank() && name.length <= 255 && name != "." && name != ".." && name.none { it == '/' || it == '\\' || it.code < 32 })
                require(mime.matches(Regex("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+")) && mime.length <= 127)
                require(size in 0..MAX_BYTES && hash.matches(Regex("[a-f0-9]{64}")))
                check(current == null) { "Cancel or save existing transfer first" }
                val dir = File(context.cacheDir, "incoming")
                check(dir.isDirectory || dir.mkdirs())
                check(dir.usableSpace >= size + 1048576)
                val id = UUID.randomUUID().toString()
                val file = File(dir, "$id.part")
                check(file.createNewFile())
                current = Transfer(id, name, mime, size, hash, file)
                status()
            }
            "file_receive_chunk" -> {
                require(args.length() == 3 && args.opt("transferId") is String && args.opt("offset") is Number && args.opt("base64") is String)
                val t = current ?: error("No active transfer")
                check(!t.complete && t.busy == null && t.id == args.getString("transferId"))
                val offset = args.getLong("offset")
                val encoded = args.getString("base64")
                require(encoded.length <= 87384)
                val bytes = Base64.decode(encoded, Base64.NO_WRAP)
                require(bytes.size in 1..CHUNK_BYTES && Base64.encodeToString(bytes, Base64.NO_WRAP) == encoded)
                check(offset == t.file.length() && offset + bytes.size <= t.size)
                RandomAccessFile(t.file, "rw").use { f ->
                    f.seek(offset)
                    try { f.write(bytes) } catch (e: Exception) { f.setLength(offset); throw e }
                }
                status()
            }
            "file_receive_cancel" -> {
                require(args.length() == 1 && args.opt("transferId") is String)
                val t = current ?: error("No active transfer")
                check(t.id == args.getString("transferId"))
                reset()
                status()
            }
            else -> error("Unsupported transfer tool")
        }
        }
    }
}
