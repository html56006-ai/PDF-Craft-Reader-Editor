package com.pdfcraft.editor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object PdfStorageManager {
    private const val PREF_NAME = "pdf_craft_storage"
    private const val KEY_RECENT = "recent_files"
    private const val KEY_FAVORITES = "favorite_files"

    fun addRecent(context: Context, item: PdfFileItem) {
        val list = getRecent(context).toMutableList()
        list.removeAll { it.uriString == item.uriString }
        list.add(0, item)
        if (list.size > 30) {
            list.subList(30, list.size).clear()
        }
        saveList(context, KEY_RECENT, list)
    }

    fun getRecent(context: Context): List<PdfFileItem> {
        return loadList(context, KEY_RECENT)
    }

    fun removeRecent(context: Context, uriString: String) {
        val list = getRecent(context).toMutableList()
        list.removeAll { it.uriString == uriString }
        saveList(context, KEY_RECENT, list)
    }

    fun addFavorite(context: Context, item: PdfFileItem) {
        val list = getFavorites(context).toMutableList()
        list.removeAll { it.uriString == item.uriString }
        list.add(0, item)
        saveList(context, KEY_FAVORITES, list)
    }

    fun getFavorites(context: Context): List<PdfFileItem> {
        return loadList(context, KEY_FAVORITES)
    }

    fun removeFavorite(context: Context, uriString: String) {
        val list = getFavorites(context).toMutableList()
        list.removeAll { it.uriString == uriString }
        saveList(context, KEY_FAVORITES, list)
    }

    private fun saveList(context: Context, key: String, list: List<PdfFileItem>) {
        val jsonArray = JSONArray()
        for (item in list) {
            val obj = JSONObject()
            obj.put("name", item.name)
            obj.put("uri", item.uriString)
            obj.put("time", item.timestamp)
            jsonArray.put(obj)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, jsonArray.toString())
            .apply()
    }

    private fun loadList(context: Context, key: String): List<PdfFileItem> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(key, "[]") ?: "[]"
        val result = mutableListOf<PdfFileItem>()
        try {
            val jsonArray = JSONArray(raw)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                result.add(
                    PdfFileItem(
                        name = obj.optString("name", "Document.pdf"),
                        uriString = obj.optString("uri", ""),
                        timestamp = obj.optLong("time", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return result
    }
}
