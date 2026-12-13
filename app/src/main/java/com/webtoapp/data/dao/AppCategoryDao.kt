package com.webtoapp.data.dao

import androidx.room.*
import com.webtoapp.data.model.AppCategory
import kotlinx.coroutines.flow.Flow

data class CategoryMove(val previous: Map<Long, Long?>, val target: Long?, val name: String?)

class CategoryConflict : IllegalStateException()

@Dao
interface AppCategoryDao {

    @Query("SELECT * FROM app_categories ORDER BY sortOrder ASC, createdAt ASC")
    fun getAllCategories(): Flow<List<AppCategory>>

    @Query("SELECT * FROM app_categories WHERE id = :id")
    suspend fun getCategoryById(id: Long): AppCategory?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: AppCategory): Long

    @Update
    suspend fun update(category: AppCategory)

    @Delete
    suspend fun delete(category: AppCategory)

    @Query("DELETE FROM app_categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM app_categories")
    suspend fun getCategoryCount(): Int

    @Query("UPDATE web_apps SET categoryId = :target WHERE id = :id AND categoryId IS :expected")
    suspend fun changeCategory(id: Long, expected: Long?, target: Long?): Int

    @Query("UPDATE web_apps SET categoryId = NULL WHERE categoryId = :id")
    suspend fun detachApps(id: Long)

    @Transaction
    suspend fun deleteWithAppsDetached(id: Long) {
        detachApps(id)
        deleteById(id)
    }

    @Transaction
    suspend fun moveApps(previous: Map<Long, Long?>, destination: AppCategory?): CategoryMove {
        require(previous.isNotEmpty())
        val category = when {
            destination == null -> null
            destination.id == 0L -> {
                val draft = destination.copy(sortOrder = getCategoryCount())
                draft.copy(id = insert(draft))
            }
            else -> getCategoryById(destination.id) ?: throw CategoryConflict()
        }
        val target = category?.id
        val changes = previous.filterValues { it != target }
        for ((id, source) in changes) {
            if (changeCategory(id, source, target) != 1) throw CategoryConflict()
        }
        return CategoryMove(changes, target, category?.name)
    }

    @Transaction
    suspend fun undoMove(move: CategoryMove) {
        for (source in move.previous.values.filterNotNull().toSet()) {
            if (getCategoryById(source) == null) throw CategoryConflict()
        }
        for ((id, source) in move.previous) {
            if (changeCategory(id, move.target, source) != 1) throw CategoryConflict()
        }
    }
}
