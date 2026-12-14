package com.webtoapp.data.dao

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class PluginProject(val id: Long, val name: String, val pluginIds: List<String>)

@Dao
interface PluginProjectDao {
    @Query("SELECT id, name, extensionModuleIds AS pluginIds FROM web_apps WHERE extensionEnabled = 1 ORDER BY name")
    fun getPluginProjects(): Flow<List<PluginProject>>
}
