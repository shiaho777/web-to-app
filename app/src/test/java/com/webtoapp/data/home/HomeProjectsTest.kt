package com.webtoapp.data.home

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.AppType
import org.junit.Test

class HomeProjectsTest {
    private val news = WebAppSummary(
        id = 1L, name = "Daily", url = "https://news.example", iconPath = null, appType = AppType.WEB,
        updatedAt = 0L, categoryId = 10L, activationEnabled = true, adBlockEnabled = true,
        announcementEnabled = false, createdAt = 0L, homeSortIndex = 1
    )
    private val preview = news.copy(
        id = 2L, name = "Ｄａｉｌｙ Preview", url = "", categoryId = null, appType = AppType.HTML,
        activationEnabled = false, announcementEnabled = true
    )
    private val docs = news.copy(id = 3L, name = "指南", appType = AppType.FRONTEND, adBlockEnabled = false)
    private val sorted = listOf(preview, news, docs)
    private val index = HomeProjectIndex(
        sorted,
        mapOf(10L to "工作", null to "未分类"),
        mapOf(AppType.WEB to "网页", AppType.HTML to "HTML", AppType.FRONTEND to "前端"),
        mapOf(ProjectFeature.AD_BLOCK to "广告拦截", ProjectFeature.ANNOUNCEMENT to "弹窗公告")
    )

    @Test
    fun queryCombinesLocalizedLabelsCategoriesAndProjectData() {
        assertThat(index.search(" 工作  news\t网页 广告 ")).containsExactly(news)
        assertThat(index.search("公告 未分类 htML")).containsExactly(preview)
        assertThat(index.search("ＤＡＩＬＹ")).containsExactly(preview, news).inOrder()
        assertThat(index.search("工作 广告 前端")).isEmpty()
        assertThat(index.search("  ")).isSameInstanceAs(sorted)
    }

    @Test
    fun filtersCombineAnyTypeWithEveryRequiredFeature() {
        val types = ProjectFilter().toggle(AppType.WEB).toggle(AppType.HTML)
        val features = types.toggle(ProjectFeature.AD_BLOCK).toggle(ProjectFeature.ACTIVATION)
        assertThat(HomeProjects(sorted, types).visible(null)).containsExactly(preview, news).inOrder()
        assertThat(HomeProjects(sorted, features).visible(null)).containsExactly(news)
        assertThat(HomeProjects(sorted, features.toggle(AppType.WEB)).visible(null)).isEmpty()
        assertThat(types.toggle(AppType.HTML).toggle(AppType.WEB).active).isFalse()
        assertThat(HomeProjects(sorted, ProjectFilter()).visible(null)).isSameInstanceAs(sorted)
    }

    @Test
    fun categoryCountsAndPreviewReflectTheSameMatches() {
        val matches = index.search("daily")
        val filter = ProjectFilter().toggle(ProjectFeature.AD_BLOCK)
        val projects = HomeProjects(matches, filter)
        assertThat(projects.counts).containsExactly(0L, 2, -1L, 1, 10L, 1)
        for (id in listOf(null, -1L, 10L, 99L)) {
            assertThat(matches.inCategory(id).count(filter::matches)).isEqualTo(projects.visible(id).size)
        }
        assertThat(HomeProjects(matches, filter.toggle(AppType.FRONTEND)).counts).containsExactly(0L, 0)
    }

    @Test
    fun filterCountsRespectCategoryAndFeatureIntersectionWhileAllowingMoreTypes() {
        val filter = ProjectFilter().toggle(AppType.FRONTEND).toggle(ProjectFeature.ACTIVATION)
        val counts = HomeFilterCounts(sorted.inCategory(10L), filter)
        assertThat(counts.total).isEqualTo(1)
        assertThat(counts.types).containsExactly(AppType.WEB, 1, AppType.FRONTEND, 1)
        assertThat(counts.features[ProjectFeature.AD_BLOCK]).isEqualTo(0)
        assertThat(counts.features[ProjectFeature.ACTIVATION]).isEqualTo(1)
        val expanded = HomeFilterCounts(sorted, filter.toggle(AppType.WEB))
        assertThat(expanded.total).isEqualTo(2)
        assertThat(expanded.features[ProjectFeature.AD_BLOCK]).isEqualTo(1)
        assertThat(expanded.features[ProjectFeature.ANNOUNCEMENT]).isEqualTo(0)
    }

    @Test
    fun hiddenSelectionCanBeRemovedWhileKeepingCurrentResults() {
        val ids = setOf(3L, 99L).toggleVisible(index.search("daily"))
        val selection = HomeSelection(sorted, ids, index.search("daily"))
        assertThat(selection.allVisibleSelected).isTrue()
        assertThat(selection.outside).containsExactly(docs)
        assertThat(selection.inside).containsExactly(preview, news).inOrder()
        assertThat(selection.retained(setOf(3L))).isEqualTo(longArrayOf(2L, 1L))
        assertThat(selection.retained(emptySet())).isEqualTo(longArrayOf(2L, 1L, 3L))
        assertThat(selection.retained(ids)).isEmpty()
        assertThat(ids.toggleVisible(selection.inside)).containsExactly(3L, 99L)
    }

    @Test
    fun reviewAfterResultsChangeNeverAddsProjectsOrResurrectsDeletedOnes() {
        val none = HomeSelection(sorted, setOf(3L), emptyList())
        assertThat(none.allVisibleSelected).isFalse()
        assertThat(none.outside).containsExactly(docs)
        val refreshed = HomeSelection(listOf(news, docs), setOf(1L, 2L), listOf(docs, news))
        assertThat(refreshed.allVisibleSelected).isFalse()
        assertThat(refreshed.retained(setOf(2L))).isEqualTo(longArrayOf(1L))
    }
}
