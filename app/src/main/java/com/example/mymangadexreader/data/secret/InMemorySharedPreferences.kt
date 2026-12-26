package com.example.mymangadexreader.data.secret

import android.content.SharedPreferences

/**
 * SharedPreferences whose contents are lost when the process ends.
 * With a [disk] store, removals and the [persistentKeys] also reach it; no other value is ever written there.
 */
internal class InMemorySharedPreferences(
    private val disk: SharedPreferences? = null,
    private val persistentKeys: Set<String> = emptySet()
) : SharedPreferences {
    private val values = mutableMapOf<String, Any>()

    @Synchronized
    override fun getAll(): MutableMap<String, *> = values.toMutableMap()

    @Synchronized
    private fun read(key: String?): Any? = values[key]

    override fun getString(key: String?, defValue: String?): String? = read(key) as String? ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (read(key) as Set<String>?)?.toMutableSet() ?: defValues

    override fun getInt(key: String?, defValue: Int): Int = read(key) as Int? ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = read(key) as Long? ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = read(key) as Float? ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = read(key) as Boolean? ?: defValue
    override fun contains(key: String?): Boolean = read(key) != null

    override fun edit(): SharedPreferences.Editor = Editor()

    // Nothing in Secret Mode observes preference changes.
    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()
        private var clearFirst = false

        private fun put(key: String?, value: Any?): SharedPreferences.Editor = apply {
            if (key != null) changes[key] = value
        }

        override fun putString(key: String?, value: String?) = put(key, value)
        override fun putStringSet(key: String?, values: MutableSet<String>?) = put(key, values?.toSet())
        override fun putInt(key: String?, value: Int) = put(key, value)
        override fun putLong(key: String?, value: Long) = put(key, value)
        override fun putFloat(key: String?, value: Float) = put(key, value)
        override fun putBoolean(key: String?, value: Boolean) = put(key, value)
        override fun remove(key: String?) = put(key, null)
        override fun clear(): SharedPreferences.Editor = apply { clearFirst = true }

        override fun commit(): Boolean {
            synchronized(this@InMemorySharedPreferences) {
                if (clearFirst) values.clear()
                changes.forEach { (key, value) ->
                    if (value == null) values.remove(key) else values[key] = value
                }
                return disk == null || commitToDisk(disk)
            }
        }

        private fun commitToDisk(disk: SharedPreferences): Boolean {
            val editor = disk.edit()
            if (clearFirst) editor.clear()
            changes.forEach { (key, value) ->
                if (value == null) editor.remove(key)
                else if (key in persistentKeys) editor.putAny(key, value)
            }
            return editor.commit()
        }

        override fun apply() {
            commit()
        }
    }
}

internal fun SharedPreferences.Editor.putAny(key: String, value: Any?) {
    when (value) {
        is String -> putString(key, value)
        is Int -> putInt(key, value)
        is Long -> putLong(key, value)
        is Float -> putFloat(key, value)
        is Boolean -> putBoolean(key, value)
    }
}
