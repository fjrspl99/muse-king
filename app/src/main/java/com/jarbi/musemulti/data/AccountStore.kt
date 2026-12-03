package com.jarbi.musemulti.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import kotlin.math.roundToInt

/**
 * JSON file store for the account list.
 *
 * The file lives in the app's internal files dir, so every process
 * (dashboard + each `:acc_XX` session) sees the same data. Reads always
 * go to disk (no in-memory cache) because another process may have
 * written since. Writes are atomic (temp file + rename) and serialised
 * across processes with a file lock, so a dashboard edit cannot clobber
 * a session activity's lifecycle update.
 */
class AccountStore(context: Context) {

    private val dir: File = context.filesDir
    private val file = File(dir, "accounts.json")
    private val lockFile = File(dir, "accounts.lock")

    /** Read the whole list, fresh from disk. Empty list if none stored. */
    fun loadAll(): List<Account> {
        if (!file.exists()) return emptyList()
        return try {
            val text = file.readText()
            if (text.isBlank()) return emptyList()
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { fromJson(it) }
            }.sortedBy { it.slot }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun load(slot: Int): Account? = loadAll().firstOrNull { it.slot == slot }

    /**
     * Read-modify-write under a cross-process lock. [mutate] receives the
     * current list and returns the new one; the result is persisted.
     */
    fun update(mutate: (List<Account>) -> List<Account>): List<Account> {
        return withLock {
            val updated = mutate(loadAll())
            writeAll(updated)
            updated
        }
    }

    /** Add an account in the first free slot (1..10). Null when full. */
    fun add(name: String): Account? {
        val clean = name.trim().ifEmpty { return null }
        var created: Account? = null
        update { list ->
            val used = list.map { it.slot }.toSet()
            val slot = (1..Slots.MAX_SLOTS).firstOrNull { it !in used }
                ?: return@update list
            created = Account(
                slot = slot,
                name = clean,
                tint = (slot - 1) % AccountTints.COUNT,
                createdAt = System.currentTimeMillis(),
                lastOpenedAt = null,
                openCount = 0,
                hasCookie = false,
                isOpen = false,
                muted = false,
                unread = 0,
                tokenPercent = null,
                lastSeenAt = null,
            )
            list + created!!
        }
        return created
    }

    fun rename(slot: Int, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        var changed = false
        update { list ->
            list.map {
                if (it.slot == slot) {
                    changed = true
                    it.copy(name = clean)
                } else {
                    it
                }
            }
        }
        return changed
    }

    fun setMuted(slot: Int, muted: Boolean) {
        update { list ->
            list.map { if (it.slot == slot) it.copy(muted = muted) else it }
        }
    }

    // -- avatar ------------------------------------------------------------

    /** Internal-storage file for a slot's avatar photo. */
    fun avatarFile(context: Context, slot: Int): File {
        val dir = File(context.filesDir, "avatars").apply { if (!exists()) mkdirs() }
        return File(dir, "acc_%02d.jpg".format(slot))
    }

    /**
     * Copy a picked image (gallery URI) into internal storage as the
     * slot's avatar: downscaled to at most 512 px on the long edge,
     * JPEG quality 85. Old avatar is replaced. Runs on a background
     * thread — callers must not call this on the main thread.
     * Returns false when the image could not be read or written.
     */
    fun saveAvatar(context: Context, slot: Int, uri: Uri): Boolean {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            } ?: return false
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return false
            var sample = 1
            while (longest / sample > 512) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return false
            val scaled = if (maxOf(decoded.width, decoded.height) > 512) {
                val ratio = 512f / maxOf(decoded.width, decoded.height)
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).roundToInt().coerceAtLeast(1),
                    (decoded.height * ratio).roundToInt().coerceAtLeast(1),
                    true,
                ).also { if (it != decoded) decoded.recycle() }
            } else {
                decoded
            }
            val target = avatarFile(context, slot)
            FileOutputStream(target).use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)) return false
            }
            if (scaled != decoded) scaled.recycle()
            update { list ->
                list.map {
                    if (it.slot == slot) it.copy(avatarPath = target.name) else it
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Remove a slot's avatar photo (file + model field). */
    fun clearAvatar(context: Context, slot: Int) {
        try {
            avatarFile(context, slot).delete()
        } catch (_: Exception) {
        }
        update { list ->
            list.map { if (it.slot == slot) it.copy(avatarPath = null) else it }
        }
    }

    /** Decode a slot's avatar bitmap, or null when missing/unreadable. */
    fun loadAvatarBitmap(context: Context, avatarPath: String?): Bitmap? {
        if (avatarPath.isNullOrBlank()) return null
        return try {
            val file = File(File(context.filesDir, "avatars"), avatarPath)
            if (!file.exists()) return null
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    fun markOpened(slot: Int) {
        update { list ->
            list.map {
                if (it.slot == slot) {
                    it.copy(
                        isOpen = true,
                        openCount = it.openCount + 1,
                        lastOpenedAt = System.currentTimeMillis(),
                        lastSeenAt = System.currentTimeMillis(),
                        unread = 0,
                    )
                } else {
                    it
                }
            }
        }
    }

    /** Heartbeat from a live session process (every ~30 s). */
    fun heartbeat(slot: Int) {
        update { list ->
            list.map {
                if (it.slot == slot) it.copy(lastSeenAt = System.currentTimeMillis()) else it
            }
        }
    }

    fun markClosed(slot: Int, hasCookie: Boolean) {
        update { list ->
            list.map {
                if (it.slot == slot) {
                    it.copy(isOpen = false, hasCookie = hasCookie, lastSeenAt = null)
                } else {
                    it
                }
            }
        }
    }

    fun setTokenPercent(slot: Int, percent: Int?) {
        update { list ->
            list.map {
                if (it.slot == slot) it.copy(tokenPercent = percent) else it
            }
        }
    }

    fun addUnread(slot: Int) {
        update { list ->
            list.map {
                if (it.slot == slot) it.copy(unread = it.unread + 1) else it
            }
        }
    }

    /**
     * Delete an account AND wipe its WebView data directory, so the
     * session is really logged out (cookies, cache, localStorage).
     * Returns false when the slot did not exist.
     */
    fun delete(context: Context, slot: Int): Boolean {
        var removed = false
        update { list ->
            val kept = list.filter {
                if (it.slot == slot) {
                    removed = true
                    false
                } else {
                    true
                }
            }
            kept
        }
        if (removed) {
            // WebView data dir for this slot: app_webview_<suffix>.
            // The dashboard runs in the main process, which never
            // created a WebView, so deleting the directory is safe here.
            // The slot's cookies/cache/localStorage all live in it, so
            // deleting it is a complete logout for that account.
            val suffix = Slots.processSuffix(slot)
            File(context.applicationInfo.dataDir, "app_webview_$suffix")
                .deleteRecursively()
            // The avatar photo belongs to the deleted account too.
            try {
                avatarFile(context, slot).delete()
            } catch (_: Exception) {
            }
        }
        return removed
    }

    // -- internals ---------------------------------------------------------

    private fun writeAll(list: List<Account>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        val tmp = File(dir, "accounts.json.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    private fun <T> withLock(block: () -> T): T {
        return RandomAccessFile(lockFile, "rw").channel.use { channel ->
            var lock: FileLock? = null
            var tries = 0
            while (lock == null && tries < 50) {
                lock = channel.tryLock()
                if (lock == null) {
                    Thread.sleep(20)
                    tries++
                }
            }
            lock?.use { block() } ?: block()
        }
    }

    private fun toJson(a: Account): JSONObject = JSONObject().apply {
        put("slot", a.slot)
        put("name", a.name)
        put("tint", a.tint)
        put("createdAt", a.createdAt)
        put("lastOpenedAt", a.lastOpenedAt ?: JSONObject.NULL)
        put("openCount", a.openCount)
        put("hasCookie", a.hasCookie)
        put("isOpen", a.isOpen)
        put("muted", a.muted)
        put("unread", a.unread)
        put("tokenPercent", a.tokenPercent ?: JSONObject.NULL)
        put("lastSeenAt", a.lastSeenAt ?: JSONObject.NULL)
        put("avatarPath", a.avatarPath ?: JSONObject.NULL)
    }

    private fun fromJson(o: JSONObject): Account = Account(
        slot = o.optInt("slot", 0),
        name = o.optString("name", ""),
        tint = o.optInt("tint", 0),
        createdAt = o.optLong("createdAt", 0L),
        lastOpenedAt = if (o.isNull("lastOpenedAt")) null else o.optLong("lastOpenedAt"),
        openCount = o.optInt("openCount", 0),
        hasCookie = o.optBoolean("hasCookie", false),
        isOpen = o.optBoolean("isOpen", false),
        muted = o.optBoolean("muted", false),
        unread = o.optInt("unread", 0),
        tokenPercent = if (o.isNull("tokenPercent")) null else o.optInt("tokenPercent"),
        lastSeenAt = if (o.isNull("lastSeenAt")) null else o.optLong("lastSeenAt"),
        avatarPath = if (o.isNull("avatarPath")) null else o.optString("avatarPath").takeIf { it.isNotBlank() },
    )
}
