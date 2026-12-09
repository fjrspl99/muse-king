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
            }.sortedBy { it.order }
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
                remainingTokens = null,
                totalTokens = null,
                freeTokens = null,
                freeTotalTokens = null,
                tokenDebug = null,
                tokenActionId = null,
                lastSeenAt = null,
                // New accounts go last in the current display order.
                order = (list.maxOfOrNull { it.order } ?: 0) + 1,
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

    /**
     * Persist a new display order (0.1.6, drag-to-reorder on the
     * dashboard). [ordered] is the full account list in the new
     * order; each account's `order` is rewritten to its position,
     * so the order survives restarts (loadAll sorts by `order`).
     * Any account missing from [ordered] keeps its place at the end.
     */
    fun saveOrder(ordered: List<Account>) {
        update { list ->
            val bySlot = list.associateBy { it.slot }
            val seen = mutableSetOf<Int>()
            var index = 0
            val result = mutableListOf<Account>()
            for (account in ordered) {
                val current = bySlot[account.slot] ?: continue
                seen.add(account.slot)
                result.add(current.copy(order = index++))
            }
            for (account in list) {
                if (account.slot !in seen) {
                    result.add(account.copy(order = index++))
                }
            }
            result
        }
    }

    // -- avatar ------------------------------------------------------------

    /** Internal-storage file for a slot's avatar photo. */
    fun avatarFile(context: Context, slot: Int): File {
        val dir = File(context.filesDir, "avatars").apply { if (!exists()) mkdirs() }
        return File(dir, "acc_%02d.jpg".format(slot))
    }

    /**
     * Why the save returns a reason, not a Boolean (0.1.3): 0.1.2
     * returned only true/false, so every failure — an unreadable
     * gallery stream, an unsupported format, a failed write — surfaced
     * as the same generic "tidak bisa menyimpan foto" and the real
     * cause was unknowable. The 0.1.2 implementation also decoded
     * straight from the content URI stream: a non-seekable gallery
     * stream (or a format BitmapFactory cannot sniff from a stream,
     * e.g. some HEIC/WebP from certain pickers) makes
     * `decodeStream` return null with no error, which is the most
     * likely cause of the user's failure. So the bytes are now copied
     * to a temp file first and decoded from the FILE (seekable,
     * retryable), and every failure step reports its own reason.
     */
    sealed interface AvatarSaveResult {
        data object Ok : AvatarSaveResult
        data class Failed(val reason: String) : AvatarSaveResult
    }

    /**
     * Copy a picked image (gallery URI) into internal storage as the
     * slot's avatar: center-cropped to square, downscaled to at most
     * 512 px on the long edge, JPEG quality 85 (~50–150 KB per
     * account). Plain Bitmap ops only — no new library, no APK growth.
     * Old avatar is replaced. Runs on a background thread — callers
     * must not call this on the main thread.
     */
    fun saveAvatar(context: Context, slot: Int, uri: Uri): AvatarSaveResult {
        val resolver = context.contentResolver
        // 1) Copy the picked bytes to a temp file first. A content-URI
        //    stream from a gallery picker is often non-seekable and
        //    can only be read once; decoding bounds + pixels from the
        //    same stream (the 0.1.2 approach) fails on such streams
        //    and on formats BitmapFactory cannot sniff from a stream.
        val tmp: File
        try {
            val avatarsDir = File(context.filesDir, "avatars").apply {
                if (!exists() && !mkdirs() && !exists()) {
                    return AvatarSaveResult.Failed("folder avatar tidak bisa dibuat")
                }
            }
            tmp = File.createTempFile("avatar_", ".tmp", avatarsDir)
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            } ?: run {
                tmp.delete()
                return AvatarSaveResult.Failed("foto tidak bisa dibaca dari galeri")
            }
            if (tmp.length() == 0L) {
                tmp.delete()
                return AvatarSaveResult.Failed("file foto kosong")
            }
        } catch (e: SecurityException) {
            return AvatarSaveResult.Failed("izin baca foto ditolak (${e.message})")
        } catch (e: Exception) {
            return AvatarSaveResult.Failed("foto tidak bisa dibaca (${e.message})")
        }

        try {
            // 2) Decode bounds from the file (seekable), then pixels.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.absolutePath, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) {
                return AvatarSaveResult.Failed(
                    "format foto tidak dikenali — coba JPG atau PNG",
                )
            }
            var sample = 1
            while (longest / sample > 1024) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeFile(tmp.absolutePath, opts)
                ?: return AvatarSaveResult.Failed(
                    "format foto tidak dikenali — coba JPG atau PNG",
                )
            // 3) Auto-crop: center-crop to square, then downscale to
            //    max 512 px. Plain Bitmap ops only.
            val side = minOf(decoded.width, decoded.height)
            val cropped = Bitmap.createBitmap(
                decoded,
                (decoded.width - side) / 2,
                (decoded.height - side) / 2,
                side,
                side,
            )
            if (cropped != decoded) decoded.recycle()
            val scaled = if (side > 512) {
                Bitmap.createScaledBitmap(cropped, 512, 512, true)
                    .also { if (it != cropped) cropped.recycle() }
            } else {
                cropped
            }
            // 4) Write atomically (temp file + rename) so a failed
            //    write never leaves a half-written avatar behind.
            val target = avatarFile(context, slot)
            val outTmp = File.createTempFile("avatar_out_", ".tmp", target.parentFile)
            try {
                FileOutputStream(outTmp).use { out ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)) {
                        return AvatarSaveResult.Failed("gagal menulis file foto")
                    }
                }
                if (!outTmp.renameTo(target)) {
                    outTmp.copyTo(target, overwrite = true)
                    outTmp.delete()
                }
            } finally {
                outTmp.delete()
                scaled.recycle()
            }
            update { list ->
                list.map {
                    if (it.slot == slot) it.copy(avatarPath = target.name) else it
                }
            }
            return AvatarSaveResult.Ok
        } catch (e: OutOfMemoryError) {
            return AvatarSaveResult.Failed("foto terlalu besar untuk memori HP")
        } catch (e: Exception) {
            return AvatarSaveResult.Failed("gagal menyimpan (${e.message})")
        } finally {
            tmp.delete()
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

    /**
     * Stores the absolute remaining/total token counts and/or the free
     * (referral) token balance read from the page (0.1.8: no percent
     * any more). A null value leaves the stored one untouched, so a
     * message that only carries some of the three never wipes the rest.
     */
    fun setTokenUsage(
        slot: Int,
        remainingTokens: Long?,
        totalTokens: Long?,
        freeTokens: Long?,
        freeTotalTokens: Long? = null,
        freeLabel: String? = null,
        freeUsedPercent: Int? = null,
    ) {
        update { list ->
            list.map {
                if (it.slot == slot) {
                    it.copy(
                        remainingTokens = remainingTokens ?: it.remainingTokens,
                        totalTokens = totalTokens ?: it.totalTokens,
                        freeTokens = freeTokens ?: it.freeTokens,
                        freeTotalTokens = freeTotalTokens ?: it.freeTotalTokens,
                        freeLabel = freeLabel ?: it.freeLabel,
                        freeUsedPercent = freeUsedPercent ?: it.freeUsedPercent,
                        // Real counts arrived: the diagnostic is stale.
                        tokenDebug = if (remainingTokens != null) null else it.tokenDebug,
                    )
                } else {
                    it
                }
            }
        }
    }

    /**
     * Stores the token-stats diagnostic string (0.1.10). Overwrites
     * the previous one; cleared when a later run reports real counts.
     */
    fun setTokenDebug(slot: Int, debug: String?) {
        update { list ->
            list.map {
                if (it.slot == slot) it.copy(tokenDebug = debug) else it
            }
        }
    }

    /**
     * Stores the fresh server-action id captured from the app's own
     * fetchSubscriptionAction call (0.1.12). Overwrites the previous
     * one; the stats uses it on the next run instead of the built-in
     * default, so a Muse redeploy stops breaking the POST.
     */
    fun setTokenActionId(slot: Int, actionId: String) {
        // 0.1.17: never persist a blank id or the literal string
        // "null" (written by the 0.1.16 optString bug) — it would
        // poison every later run's injected id.
        if (actionId.isBlank() || actionId == "null") return
        update { list ->
            list.map {
                if (it.slot == slot) it.copy(tokenActionId = actionId) else it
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
        put("remainingTokens", a.remainingTokens ?: JSONObject.NULL)
        put("totalTokens", a.totalTokens ?: JSONObject.NULL)
        put("freeTokens", a.freeTokens ?: JSONObject.NULL)
        put("freeTotalTokens", a.freeTotalTokens ?: JSONObject.NULL)
        put("freeLabel", a.freeLabel ?: JSONObject.NULL)
        put("freeUsedPercent", a.freeUsedPercent ?: JSONObject.NULL)
        put("tokenDebug", a.tokenDebug ?: JSONObject.NULL)
        put("tokenActionId", a.tokenActionId ?: JSONObject.NULL)
        put("lastSeenAt", a.lastSeenAt ?: JSONObject.NULL)
        put("avatarPath", a.avatarPath ?: JSONObject.NULL)
        put("order", a.order)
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
        remainingTokens = if (o.isNull("remainingTokens")) null else o.optLong("remainingTokens"),
        totalTokens = if (o.isNull("totalTokens")) null else o.optLong("totalTokens"),
        freeTokens = if (o.isNull("freeTokens")) null else o.optLong("freeTokens"),
        freeTotalTokens = if (o.isNull("freeTotalTokens")) null else o.optLong("freeTotalTokens"),
        freeLabel = if (o.isNull("freeLabel")) null else o.optString("freeLabel").takeIf { it.isNotBlank() },
        freeUsedPercent = if (o.isNull("freeUsedPercent")) null else o.optInt("freeUsedPercent").takeIf { it in 0..100 },
        tokenDebug = if (o.isNull("tokenDebug")) null else o.optString("tokenDebug"),
        tokenActionId = if (o.isNull("tokenActionId")) null else o.optString("tokenActionId"),
        lastSeenAt = if (o.isNull("lastSeenAt")) null else o.optLong("lastSeenAt"),
        avatarPath = if (o.isNull("avatarPath")) null else o.optString("avatarPath").takeIf { it.isNotBlank() },
        // Old files have no "order" key — fall back to the slot, which
        // reproduces the pre-0.1.6 slot order exactly.
        order = if (o.has("order")) o.optInt("order") else o.optInt("slot", 0),
    )
}
