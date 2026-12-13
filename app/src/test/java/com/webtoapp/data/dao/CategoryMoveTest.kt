package com.webtoapp.data.dao

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.home.HomeProjects
import com.webtoapp.data.home.toggleVisible
import com.webtoapp.data.model.AppCategory
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.AppCategoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CategoryMoveTest {
    private lateinit var database: AppDatabase
    private lateinit var categories: AppCategoryRepository
    private lateinit var work: AppCategory
    private lateinit var personal: AppCategory
    private var first = 0L
    private var second = 0L
    private var third = 0L
    private val apps get() = database.webAppDao()

    @Before
    fun prepare(): Unit = runBlocking {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java
        ).build()
        categories = AppCategoryRepository(database.appCategoryDao())
        suspend fun create(name: String): AppCategory {
            val draft = AppCategory(name = name)
            return draft.copy(id = categories.createCategory(draft))
        }
        work = create("Work")
        personal = create("Personal")
        first = apps.insert(WebApp(name = "News", url = "https://daily.example", updatedAt = 17, homeSortIndex = 5))
        second = apps.insert(WebApp(name = "Newspaper", url = "https://daily.example/2", categoryId = work.id))
        third = apps.insert(WebApp(name = "News", url = "https://other.example", categoryId = personal.id))
    }

    @After
    fun close() = database.close()

    @Test
    fun moveAndUndoOnlyChangeCategory(): Unit = runBlocking {
        val before = apps.getAllWebApps().first()
        val move = categories.moveApps(mapOf(first to null, second to work.id, third to personal.id), personal)
        assertThat(move.previous).containsExactly(first, null, second, work.id)
        assertThat(apps.getAllWebApps().first()).containsExactlyElementsIn(before.map { it.copy(categoryId = personal.id) })
        categories.undoMove(move)
        assertThat(apps.getAllWebApps().first()).containsExactlyElementsIn(before)
    }

    @Test
    fun creatingDestinationAndMovingAreAtomic() {
        assertThrows(CategoryConflict::class.java) {
            runBlocking { categories.moveApps(mapOf(first to null, second to null), AppCategory(name = "New")) }
        }
        runBlocking {
            assertThat(categories.getCategoryCount()).isEqualTo(2)
            assertThat(apps.getWebAppById(first)!!.categoryId).isNull()
            assertThat(apps.getWebAppById(second)!!.categoryId).isEqualTo(work.id)
        }
    }

    @Test
    fun undoDoesNotOverwriteANewerMove() {
        val move = runBlocking {
            val changed = categories.moveApps(mapOf(first to null, second to work.id), AppCategory(name = "New"))
            categories.moveApps(mapOf(second to changed.target), personal)
            changed
        }
        assertThrows(CategoryConflict::class.java) { runBlocking { categories.undoMove(move) } }
        runBlocking {
            assertThat(apps.getWebAppById(first)!!.categoryId).isEqualTo(move.target)
            assertThat(apps.getWebAppById(second)!!.categoryId).isEqualTo(personal.id)
        }
    }

    @Test
    fun deletedCategoriesCannotBecomeDestinations() {
        val move = runBlocking {
            val change = categories.moveApps(mapOf(second to work.id), null)
            categories.deleteCategory(work)
            categories.deleteCategory(personal)
            assertThat(apps.getWebAppById(third)!!.categoryId).isNull()
            change
        }
        assertThrows(CategoryConflict::class.java) { runBlocking { categories.undoMove(move) } }
        assertThrows(CategoryConflict::class.java) {
            runBlocking { categories.moveApps(mapOf(first to null), personal) }
        }
    }

    @Test
    fun searchAndSelectAllRespectVisibleMatches(): Unit = runBlocking {
        val summaries = apps.getAllWebAppSummaries().first()
        val search = HomeProjects(summaries, "  NeWs   DAILY ")
        assertThat(search.visible(null).map { it.id }).containsExactly(first, second)
        assertThat(search.counts).containsExactly(0L, 2, -1L, 1, work.id, 1)
        assertThat(search.visible(personal.id)).isEmpty()
        val selected = setOf(third).toggleVisible(search.visible(null))
        assertThat(selected).containsExactly(first, second, third)
        assertThat(selected.toggleVisible(search.visible(null))).containsExactly(third)
        assertThat(selected.toggleVisible(search.visible(work.id))).containsExactly(first, third)
        assertThat(selected.toggleVisible(search.visible(-1L))).containsExactly(second, third)
        assertThat(selected.toggleVisible(emptyList())).isEqualTo(selected)
    }
}
