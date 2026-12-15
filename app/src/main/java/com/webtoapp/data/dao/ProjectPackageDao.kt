package com.webtoapp.data.dao

import androidx.room.Dao
import androidx.room.Query
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.util.AppConstants

internal data class ProjectPackage(
    val name: String,
    val packageName: String?,
    val apkExportConfig: ApkExportConfig?
) {
    fun matches(value: String): Boolean {
        val custom = apkExportConfig?.customPackageName?.takeIf(AppConstants::isValidPackageName)
        return (custom ?: packageName) == value
    }
}

@Dao
internal interface ProjectPackageDao {
    @Query("""
        SELECT name, packageName, apkExportConfig FROM web_apps
        WHERE id != :projectId AND (packageName = :value OR instr(apkExportConfig, :value) > 0)
    """)
    suspend fun candidates(projectId: Long, value: String): List<ProjectPackage>
}
