package com.webtoapp.core.wordpress

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.core.sample.TypedSampleProject

object WordPressSampleManager {

    fun getSampleProjects(): List<TypedSampleProject> {
        val suffix = SampleProjectExtractor.getLanguageSuffix()
        return listOf(
            TypedSampleProject(
                id = "wp-blog$suffix",
                name = Strings.sampleWpBlogName,
                description = Strings.sampleWpBlogDesc,
                frameworkName = "WordPress",
                icon = "book",
                tags = listOf("WordPress", Strings.sampleTagBlog, Strings.sampleTagSqlite)
            ),
            TypedSampleProject(
                id = "wp-woocommerce$suffix",
                name = Strings.sampleWpWooName,
                description = Strings.sampleWpWooDesc,
                frameworkName = "WordPress",
                icon = "list",
                tags = listOf("WordPress", "CSV", "JS")
            ),
            TypedSampleProject(
                id = "wp-portfolio$suffix",
                name = Strings.sampleWpPortfolioName,
                description = Strings.sampleWpPortfolioDesc,
                frameworkName = "WordPress",
                icon = "link",
                tags = listOf("WordPress", "JSON")
            )
        )
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String
    ): Result<String> = SampleProjectExtractor.extractSampleProject(context, projectId)
}
