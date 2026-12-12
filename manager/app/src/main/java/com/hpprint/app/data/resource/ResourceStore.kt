package com.hpprint.app.data.resource

import android.content.Context

/** 打印资源参数持久化与最近使用记录。 */
object ResourceStore {

    private const val PREFS = "print_resources"
    private const val RECENT = "recent_tools"

    fun load(context: Context, toolId: String): MutableMap<String, String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val out = LinkedHashMap<String, String>()
        out.putAll(ResourceDefaults.defaults(toolId))
        for (key in out.keys) {
            prefs.getString("$toolId.$key", null)?.let { out[key] = it }
        }
        return out
    }

    fun save(context: Context, toolId: String, params: Map<String, String>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().apply {
            params.forEach { (key, value) -> putString("$toolId.$key", value) }
        }.apply()
    }

    fun markRecent(context: Context, toolId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getString(RECENT, "").orEmpty().split(',')
            .map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        current.remove(toolId)
        current.add(0, toolId)
        prefs.edit().putString(RECENT, current.take(8).joinToString(",")).apply()
    }

    fun recent(context: Context): List<ResourceTool> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(RECENT, "").orEmpty().split(',')
            .map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { ResourceCatalog.byId[it] }
    }
}
