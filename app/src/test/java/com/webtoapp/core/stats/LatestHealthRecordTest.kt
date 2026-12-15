package com.webtoapp.core.stats

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class LatestHealthRecordTest {
    @Test
    fun futureRecordCannotHideTheNextCheckAfterClockRollback() = runTest {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val url = "http://example.test/"
            val id = db.webAppDao().insert(WebApp(name = "Clock", url = url))
            val dao = db.appUsageStatsDao()
            val now = System.currentTimeMillis()
            val future = AppHealthRecord(appId = id, url = url, status = HealthStatus.OFFLINE, checkedAt = now + 3_600_000)
            dao.insertHealthRecord(future)
            assertThat(dao.getAllLatestHealthRecords().first()).isEmpty()
            assertThat(dao.getLatestHealthRecord(id)).isNull()
            dao.insertHealthRecord(future.copy(checkedAt = now - 5000))
            dao.insertHealthRecord(future.copy(checkedAt = now - 5000, status = HealthStatus.ONLINE))
            dao.insertHealthRecord(future.copy(checkedAt = now - 9000))
            assertThat(dao.getAllLatestHealthRecords().first().single().status).isEqualTo(HealthStatus.ONLINE)
            assertThat(dao.getLatestHealthRecordFlow(id).first()?.status).isEqualTo(HealthStatus.ONLINE)
            assertThat(dao.getLatestHealthRecord(id)?.status).isEqualTo(HealthStatus.ONLINE)
            assertThat(dao.getUptimePercent(id, 0)).isEqualTo(1f / 3)
            assertThat(dao.getHealthHistory(id, 0).first()).hasSize(4)
        } finally {
            db.close()
        }
    }
}
