package com.example.mymangadexreader.data

import android.content.Context
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.SavedFilterPresetEntity
import com.example.mymangadexreader.data.local.SearchHistoryEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.UUID

data class SavedFilterPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val statuses: List<String> = emptyList(),
    val includedTagIds: List<String> = emptyList(),
    val excludedTagIds: List<String> = emptyList(),
    val originalLanguages: List<String> = emptyList(),
    val demographics: List<String> = emptyList(),
    val sortOption: String = "FOLLOWED_COUNT"
)

object SearchFilterManager {
    private const val MAX_HISTORY = 10

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var db: AppDatabase? = null
    private val gson = Gson()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistoryFlow: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _savedPresets = MutableStateFlow<List<SavedFilterPreset>>(emptyList())
    val savedPresetsFlow: StateFlow<List<SavedFilterPreset>> = _savedPresets.asStateFlow()

    fun init(context: Context) {
        if (db != null) return
        val database = AppDatabase.getInstance(context)
        db = database

        runBlocking(Dispatchers.IO) {
            _searchHistory.value = database.searchFilterDao().getSearchHistory().take(MAX_HISTORY).map { it.query }
            _savedPresets.value = database.searchFilterDao().getPresets().map { it.toModel() }
        }

        database.searchFilterDao().observeSearchHistory()
            .onEach { list -> _searchHistory.value = list.map { it.query } }
            .launchIn(scope)

        database.searchFilterDao().observePresets()
            .onEach { list -> _savedPresets.value = list.map { it.toModel() } }
            .launchIn(scope)
    }

    fun addSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val next = (listOf(clean) + _searchHistory.value.filterNot { it.equals(clean, ignoreCase = true) })
            .take(MAX_HISTORY)
        _searchHistory.value = next
        db?.let { database ->
            scope.launch {
                database.searchFilterDao().upsertSearchQuery(
                    SearchHistoryEntity(query = clean, searchedAt = System.currentTimeMillis())
                )
            }
        }
    }

    fun removeSearchQuery(query: String) {
        _searchHistory.value = _searchHistory.value.filterNot { it == query }
        db?.let { database ->
            scope.launch { database.searchFilterDao().deleteSearchQuery(query) }
        }
    }

    fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        db?.let { database ->
            scope.launch { database.searchFilterDao().clearSearchHistory() }
        }
    }

    fun savePreset(preset: SavedFilterPreset) {
        val next = listOf(preset) + _savedPresets.value.filterNot { it.id == preset.id }
        _savedPresets.value = next
        db?.let { database ->
            scope.launch {
                database.searchFilterDao().upsertPreset(preset.toEntity())
            }
        }
    }

    fun deletePreset(id: String) {
        _savedPresets.value = _savedPresets.value.filterNot { it.id == id }
        db?.let { database ->
            scope.launch { database.searchFilterDao().deletePreset(id) }
        }
    }

    fun replaceAll(history: List<String>, presets: List<SavedFilterPreset>) {
        val cleanHistory = history.take(MAX_HISTORY)
        _searchHistory.value = cleanHistory
        _savedPresets.value = presets
        db?.let { database ->
            scope.launch {
                val now = System.currentTimeMillis()
                database.searchFilterDao().upsertSearchQueries(
                    cleanHistory.mapIndexed { i, q -> SearchHistoryEntity(query = q, searchedAt = now - i) }
                )
                database.searchFilterDao().upsertPresets(presets.map { it.toEntity() })
            }
        }
    }

    private fun SavedFilterPreset.toEntity() = SavedFilterPresetEntity(
        id = id,
        name = name,
        statusesJson = gson.toJson(statuses),
        includedTagIdsJson = gson.toJson(includedTagIds),
        excludedTagIdsJson = gson.toJson(excludedTagIds),
        originalLanguagesJson = gson.toJson(originalLanguages),
        demographicsJson = gson.toJson(demographics),
        sortOption = sortOption
    )

    private fun SavedFilterPresetEntity.toModel(): SavedFilterPreset {
        val listType = object : TypeToken<List<String>>() {}.type
        fun parse(json: String): List<String> = try {
            gson.fromJson<List<String>>(json, listType) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        return SavedFilterPreset(
            id = id,
            name = name,
            statuses = parse(statusesJson),
            includedTagIds = parse(includedTagIdsJson),
            excludedTagIds = parse(excludedTagIdsJson),
            originalLanguages = parse(originalLanguagesJson),
            demographics = parse(demographicsJson),
            sortOption = sortOption
        )
    }
}
