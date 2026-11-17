package com.dextral.recorder.data

import android.content.Context
import com.dextral.recorder.core.QualityPreset
import com.dextral.recorder.core.SortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small SharedPreferences store: quality, sort order and favourites (by file name). */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("recorder", Context.MODE_PRIVATE)

    private val _preset = MutableStateFlow(QualityPreset.fromName(sp.getString("preset", null)))
    val preset: StateFlow<QualityPreset> = _preset.asStateFlow()
    fun setPreset(p: QualityPreset) { sp.edit().putString("preset", p.name).apply(); _preset.value = p }

    private val _sort = MutableStateFlow(SortOrder.entries.firstOrNull { it.name == sp.getString("sort", null) } ?: SortOrder.NEWEST)
    val sort: StateFlow<SortOrder> = _sort.asStateFlow()
    fun setSort(s: SortOrder) { sp.edit().putString("sort", s.name).apply(); _sort.value = s }

    private val _favs = MutableStateFlow(sp.getStringSet("favs", emptySet())!!.toSet())
    val favourites: StateFlow<Set<String>> = _favs.asStateFlow()

    private fun putFavs(s: Set<String>) { sp.edit().putStringSet("favs", s).apply(); _favs.value = s }
    fun toggleFavourite(name: String) = putFavs(if (name in _favs.value) _favs.value - name else _favs.value + name)
    fun renameFavourite(old: String, new: String) { if (old in _favs.value) putFavs(_favs.value - old + new) }
    fun removeFavourite(name: String) { if (name in _favs.value) putFavs(_favs.value - name) }
}
