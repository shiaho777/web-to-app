package com.webtoapp.data.dao

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.flow.first

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class WebAppDaoHttpWebAppsTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: WebAppDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.webAppDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `monitor includes HTTP and HTTPS web projects only`() = runTest {
        dao.insert(WebApp(name = "A", url = "http://a.com", appType = AppType.WEB))
        dao.insert(WebApp(name = "B", url = "https://b.com", appType = AppType.WEB))
        dao.insert(WebApp(name = "C", url = "http://c.com", appType = AppType.HTML))

        dao.insert(WebApp(name = "D", url = "file:///site", appType = AppType.WEB))
        val apps = dao.getHttpWebApps().first()

        assertThat(apps.map { it.name }).containsExactly("A", "B")
    }

    @Test
    fun `http web apps still match uppercase HTTPS scheme`() = runTest {
        dao.insert(WebApp(name = "A", url = "HTTPS://a.com", appType = AppType.WEB))

        val apps = dao.getHttpWebApps().first()

        assertThat(apps).hasSize(1)
        assertThat(apps.single().name).isEqualTo("A")
    }

    @Test
    fun `monitor query does not load or parse project settings`() = runTest {
        val app = WebApp(name = "Test", url = "https://example.test")
        val id = dao.insert(app)
        db.openHelper.writableDatabase.execSQL("UPDATE web_apps SET webViewConfig = 'malformed'")

        assertThat(dao.getHttpWebApps().first())
            .containsExactly(WebAppStartupCandidate(id, app.name, app.url, app.updatedAt))
    }
}
