package com.webtoapp.data.repository

import com.webtoapp.data.dao.AppCategoryDao
import com.webtoapp.data.dao.CategoryMove
import com.webtoapp.data.model.AppCategory
import kotlinx.coroutines.flow.Flow

class AppCategoryRepository(private val categoryDao: AppCategoryDao) {

    val allCategories: Flow<List<AppCategory>> = categoryDao.getAllCategories()

    suspend fun getCategoryById(id: Long): AppCategory? = categoryDao.getCategoryById(id)

    suspend fun createCategory(category: AppCategory): Long {
        return categoryDao.insert(category)
    }

    suspend fun updateCategory(category: AppCategory) {
        categoryDao.update(category)
    }

    suspend fun deleteCategory(category: AppCategory) {
        categoryDao.deleteWithAppsDetached(category.id)
    }

    suspend fun deleteCategoryById(id: Long) {
        categoryDao.deleteWithAppsDetached(id)
    }

    suspend fun moveApps(previous: Map<Long, Long?>, destination: AppCategory?): CategoryMove =
        categoryDao.moveApps(previous, destination)

    suspend fun undoMove(move: CategoryMove) = categoryDao.undoMove(move)

    suspend fun getCategoryCount(): Int = categoryDao.getCategoryCount()
}
