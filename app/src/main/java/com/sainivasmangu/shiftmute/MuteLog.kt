package com.sainivasmangu.shiftmute

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

// Data class to represent a muted log entry
data class MuteLog(
    val appId: String,
    val appLabel: String,
    val timestamp: Long
)

// Store to manage mute logs with persistence and reactive updates
class MutedLogStore(
    private val context: Context,
    private val onMuteLogAdded: ((MuteLog) -> Unit)? = null
) {
    // Internal storage for mute logs
    private val muteLogs = ConcurrentHashMap<String, MutableList<MuteLog>>()
    
    // Shared preferences for persistence
    private val prefs = context.getSharedPreferences("mute_logs", Context.MODE_PRIVATE)
    
    // Flow for reactive log updates
    private val _logs = MutableStateFlow<List<MuteLog>>(emptyList())
    val logs: StateFlow<List<MuteLog>> = _logs.asStateFlow()
    
    companion object {
        const val PREFS_NAME = "mute_logs"
        const val MUTE_LIST_KEY = "mute_list"
    }
    
    fun emit(value: List<MuteLog>) {
        val now = System.currentTimeMillis()
        // Keep only logs within the last 10 minutes
        val cutoff = now - (10 * 60 * 1000L)
        val filtered = value.filter { it.timestamp >= cutoff }
        
        // Group by app ID
        filtered.groupBy { it.appId }.forEach { (appId, logList) ->
            val mutableList = mutableListOf(*logList.toTypedArray())
            var existing = muteLogs[appId]
            if (existing == null) {
                existing = mutableList
                muteLogs[appId] = existing
            } else {
                val unique = mutableList.filter { !existing.contains(it) }
                existing.addAll(unique)
            }
        }
        
        // Notify observer
        filtered.forEach { onMuteLogAdded?.invoke(it) }
        
        // Update flow
        _logs.value = muteLogs.entries.flatMap { (_, list) -> list }.sortedByDescending { it.timestamp }
    }
}
