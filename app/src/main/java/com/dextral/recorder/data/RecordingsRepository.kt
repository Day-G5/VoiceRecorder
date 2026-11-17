package com.dextral.recorder.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.dextral.recorder.audio.AudioFiles
import com.dextral.recorder.core.QualityPreset
import com.dextral.recorder.core.RecordingInfo
import com.dextral.recorder.core.RecordingNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime

/** Recordings live in app-private storage (filesDir/recordings): no storage permission is needed. */
class RecordingsRepository(context: Context, private val prefs: Prefs) {
    private val appContext = context.applicationContext
    val dir: File = File(appContext.filesDir, "recordings").apply { mkdirs() }

    private val _items = MutableStateFlow<List<RecordingInfo>>(emptyList())
    val items: StateFlow<List<RecordingInfo>> = _items.asStateFlow()

    private val durations = HashMap<String, Pair<Long, Long>>() // name -> (lastModified, durationMs)

    fun file(name: String) = File(dir, name)

    fun exists(name: String) = File(dir, name).exists()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val list = (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && !RecordingNames.isPart(it.name) && it.extension.lowercase() in setOf("m4a", "wav") }
            .map { f ->
                val cached = durations[f.name]
                val d = if (cached != null && cached.first == f.lastModified()) cached.second
                else AudioFiles.durationMs(f).also { durations[f.name] = f.lastModified() to it }
                RecordingInfo(f.name, d, f.lastModified(), f.length())
            }
        _items.value = list
    }

    /** Recovers unfinished recordings left by a crash or kill; call off the main thread when no recording is active. */
    suspend fun recover(): Int = withContext(Dispatchers.IO) { AudioFiles.recoverAll(dir) { activeParts.toSet() } }

    /** Part files currently being written; recovery must never touch them. */
    private val activeParts: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun releasePart(file: File) { activeParts.remove(file.name) }

    fun newPartFile(preset: QualityPreset): Pair<File, String> {
        val base = RecordingNames.defaultBase(LocalDateTime.now())
        val finalName = RecordingNames.unique(base, preset.extension) {
            val part = RecordingNames.partName(RecordingNames.baseOf(it), preset.streamExtension)
            exists(it) || File(dir, part).exists() || part in activeParts
        }
        val finalBase = RecordingNames.baseOf(finalName)
        val part = RecordingNames.partName(finalBase, preset.streamExtension)
        activeParts.add(part) // registered before the file exists
        return File(dir, part) to finalName
    }

    /** Returns the new name, or null if [input] is not a usable name or the rename failed. */
    suspend fun rename(info: RecordingInfo, input: String): String? = withContext(Dispatchers.IO) {
        val ext = RecordingNames.extOf(info.name)
        val target = RecordingNames.renamed(input, ext, info.name) { exists(it) } ?: return@withContext null
        if (target == info.name) return@withContext target
        if (!file(info.name).renameTo(file(target))) return@withContext null
        durations.remove(info.name)
        prefs.renameFavourite(info.name, target)
        refresh()
        target
    }

    suspend fun delete(info: RecordingInfo) = withContext(Dispatchers.IO) {
        file(info.name).delete()
        durations.remove(info.name)
        prefs.removeFavourite(info.name)
        refresh()
    }

    /** Saves a copy to Music/Recordings (API 29+). Returns false on older versions (the UI uses the file picker there) or failure. */
    suspend fun exportToMusic(info: RecordingInfo): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, info.name)
            put(MediaStore.Audio.Media.MIME_TYPE, mime(info.name))
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Recordings")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
        try {
            resolver.openOutputStream(uri)!!.use { out -> file(info.name).inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    /** Copies a recording to a user-chosen document (Storage Access Framework; used below API 29). */
    suspend fun copyTo(info: RecordingInfo, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            appContext.contentResolver.openOutputStream(uri)!!.use { out -> file(info.name).inputStream().use { it.copyTo(out) } }
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        fun mime(name: String) = if (name.endsWith(".wav", true)) "audio/wav" else "audio/mp4"
    }
}
