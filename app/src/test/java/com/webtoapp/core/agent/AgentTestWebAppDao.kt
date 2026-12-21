package com.webtoapp.core.agent

import com.webtoapp.data.dao.WebAppDao
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.flow.first

internal interface AgentTestWebAppDao : WebAppDao {
    override suspend fun entryMatches(entryId: String): List<WebApp> =
        getAllWebApps().first().filter { it.entryId == entryId }.take(2)

    override suspend fun pinEntrySigner(id: Long, entryId: String, signer: String): Int {
        val app = entryMatches(entryId).singleOrNull() ?: return 0
        if (app.id != id || (app.entrySigner != null && app.entrySigner != signer)) return 0
        update(app.copy(entrySigner = signer))
        return 1
    }
}
