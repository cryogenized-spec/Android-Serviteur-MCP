package org.serviteur.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Markdown vault selected by the owner through Android's system folder picker. */
class VaultTools(private val context: Context) {
    companion object {
        val names = listOf("vault_status", "vault_list", "vault_read", "vault_create", "vault_update", "vault_mkdir")
        private val coordinator = VaultWriteCoordinator()
        data class VaultGrant(val selectedTree: Uri, val generation: Long)
        fun vaultGrant(): VaultGrant? = coordinator.withPermissionGate {
            tree?.let { VaultGrant(it, coordinator.snapshot()) }
        }
        fun sendWhileVaultAuthorized(grant: VaultGrant, send: () -> Unit): Boolean =
            coordinator.sendIfAuthorized(grant.generation, {
                SessionService.active && tree == grant.selectedTree
            }, send)
        private var tree: Uri? = null
        private var writable = false
        fun setShare(selectedTree: Uri?, allowWrites: Boolean = false) {
            coordinator.revoke {
                tree = selectedTree
                writable = selectedTree != null && allowWrites
            }
        }
        private fun authorized(epoch: Long, expectedTree: Uri, forWrite: Boolean = true) {
            coordinator.requireGrant(epoch) {
                SessionService.active && tree == expectedTree && (!forWrite || writable)
            }
        }
        private const val MAX_BYTES = 65536
    }
    private val resolver = context.contentResolver
    private data class Entry(val uri: Uri, val name: String, val mime: String, val size: Long?, val modified: Long?)
    private val directoryMime = DocumentsContract.Document.MIME_TYPE_DIR
    private fun parts(path: String): List<String> {
        require(path.length <= 1024)
        if (path.isEmpty()) return emptyList()
        return path.split('/').also { segments ->
            require(segments.size <= 32 && segments.all { it.isNotBlank() && it.length <= 255 && !it.startsWith(".") && !it.contains('\\') && it.none { c -> c.code < 32 } })
        }
    }
    private fun children(selected: Uri, parent: Uri): List<Entry> {
        val childUri = DocumentsContract.buildChildDocumentsUriUsingTree(selected, DocumentsContract.getDocumentId(parent))
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val result = mutableListOf<Entry>()
        resolver.query(childUri, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (name.startsWith(".") || name.contains('/') || name.contains('\\') || name.any { it.code < 32 }) continue
                result.add(Entry(DocumentsContract.buildDocumentUriUsingTree(selected, c.getString(0)), name, c.getString(2) ?: "",
                    if (c.isNull(3)) null else c.getLong(3), if (c.isNull(4)) null else c.getLong(4)))
            }
        } ?: error("Cannot enumerate folder")
        return result.sortedBy { it.name }
    }
    private fun lookup(selected: Uri, parent: Uri, name: String): Entry? {
        val matches = children(selected, parent).filter { it.name == name }
        check(matches.size <= 1) { "Ambiguous document name" }
        return matches.firstOrNull()
    }
    private fun folder(selected: Uri, path: List<String>): Uri {
        var parent = DocumentsContract.buildDocumentUriUsingTree(selected, DocumentsContract.getTreeDocumentId(selected))
        for (part in path) {
            val entry = lookup(selected, parent, part) ?: error("Folder not found")
            check(entry.mime == directoryMime) { "Not a folder" }
            parent = entry.uri
        }
        return parent
    }
    private fun markdown(path: List<String>) {
        require(path.isNotEmpty() && path.last().endsWith(".md", ignoreCase = true)) { "Markdown file required" }
    }
    private fun read(uri: Uri): ByteArray {
        return resolver.openInputStream(uri)?.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                check(out.size() + n <= MAX_BYTES) { "Note exceeds transfer size" }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: error("Cannot read note")
    }
    private fun hash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun decode(bytes: ByteArray): String = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    /**
     * The SAF provider may truncate the existing note *inside* openOutputStream("wt")
     * before returning the stream. A later permission check must not abandon that
     * already-destructive operation. The brief authorization check and share
     * revocation are linearized by VaultWriteCoordinator. Once committed, provider
     * I/O and any recovery run under a separate lock that the UI never takes.
     * The owner can revoke immediately; an already-committed write is allowed to
     * finish safely, but no new write can pass authorization after revocation.
     *
     * SAF is not a transactional filesystem. Recovery is best-effort when a
     * provider fails, with the original bytes retained for restoration.
     */
    private fun write(uri: Uri, bytes: ByteArray, previous: ByteArray? = null) {
        try {
            resolver.openOutputStream(uri, "wt")?.use { stream ->
                stream.write(bytes)
            } ?: error("Cannot write note")
            check(read(uri).contentEquals(bytes)) { "Write verification failed" }
        } catch (original: Exception) {
            if (previous != null) {
                try {
                    resolver.openOutputStream(uri, "wt")?.use { stream ->
                        stream.write(previous)
                    } ?: error("Could not restore previous note")
                    check(read(uri).contentEquals(previous)) { "Recovery verification failed" }
                } catch (restoreFailure: Exception) {
                    original.addSuppressed(restoreFailure)
                }
            }
            throw original
        }
    }
    @Synchronized fun execute(tool: String, args: JSONObject, grant: VaultGrant?): JSONObject {
        if (tool == "vault_status") {
            require(args.length() == 0)
            val (selected, allowsWrites) = coordinator.withPermissionGate { (tree != null) to writable }
            return JSONObject().put("selected", selected).put("writable", allowsWrites)
                .put("scope", "selected directory tree").put("maxNoteBytes", MAX_BYTES)
        }
        checkNotNull(grant) { "Vault not shared" }
        val (sharedTree, epoch) = grant
        val authorizeWrite = { authorized(epoch, sharedTree) }
        authorized(epoch, sharedTree, false)
        require(args.opt("path") is String)
        val path = args.getString("path")
        val segments = parts(path)
        if (tool == "vault_list") {
            require(args.length() == 1)
            val entries = children(sharedTree, folder(sharedTree, segments))
            val visible = entries.filter { it.mime == directoryMime || it.name.endsWith(".md", true) }
            authorized(epoch, sharedTree, false)
            return JSONObject().put("path", path).put("entries", JSONArray(visible.take(500).map {
                JSONObject().put("name", it.name).put("directory", it.mime == directoryMime)
                    .put("sizeBytes", it.size ?: JSONObject.NULL).put("modifiedUnixMs", it.modified ?: JSONObject.NULL)
            })).put("truncated", visible.size > 500)
        }
        if (tool == "vault_mkdir") {
            require(args.length() == 1 && segments.isNotEmpty())
            authorizeWrite()
            val parent = folder(sharedTree, segments.dropLast(1))
            check(lookup(sharedTree, parent, segments.last()) == null) { "Path exists" }
            coordinator.commit(authorizeWrite) {
                val created = DocumentsContract.createDocument(resolver, parent, directoryMime, segments.last())
                    ?: error("Cannot create directory")
                val actual = lookup(sharedTree, parent, segments.last())
                check(actual?.uri == created || actual != null && actual.mime == directoryMime) { "Provider changed folder name" }
            }
            authorizeWrite()
            return JSONObject().put("path", path).put("created", true)
        }
        markdown(segments)
        val parent = folder(sharedTree, segments.dropLast(1))
        val entry = lookup(sharedTree, parent, segments.last())
        if (tool == "vault_read") {
            require(args.length() == 1)
            check(entry != null && entry.mime != directoryMime) { "Note not found" }
            val bytes = read(entry.uri)
            authorized(epoch, sharedTree, false)
            return JSONObject().put("path", path).put("text", decode(bytes)).put("sha256", hash(bytes)).put("bytes", bytes.size)
        }
        authorizeWrite()
        require(args.opt("text") is String)
        val bytes = args.getString("text").toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES)
        if (tool == "vault_create") {
            require(args.length() == 2)
            check(entry == null) { "Note already exists" }
            coordinator.commit(authorizeWrite) {
                val uri = DocumentsContract.createDocument(resolver, parent, "text/markdown", segments.last())
                    ?: error("Cannot create note")
                val actual = lookup(sharedTree, parent, segments.last())
                check(actual?.uri == uri) { "Provider changed note name" }
                write(uri, bytes)
            }
        } else if (tool == "vault_update") {
            require(args.length() == 3 && args.opt("expectedSha256") is String)
            check(entry != null && entry.mime != directoryMime) { "Note not found" }
            val old = read(entry.uri)
            authorizeWrite()
            check(hash(old) == args.getString("expectedSha256")) { "Revision conflict; read the note again" }
            coordinator.commit(authorizeWrite) { write(entry.uri, bytes, old) }
        } else error("Unknown vault tool")
        authorizeWrite()
        return JSONObject().put("path", path).put("sha256", hash(bytes)).put("bytes", bytes.size).put("verified", true)
    }
}
