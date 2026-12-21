package com.webtoapp.data.database

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.webtoapp.data.converter.Converters
import com.webtoapp.data.dao.PluginProjectDao
import com.webtoapp.data.dao.ProjectPackageDao
import com.webtoapp.data.dao.WebAppDao
import com.webtoapp.data.dao.AppCategoryDao
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.AppCategory
import com.webtoapp.core.stats.AppUsageStats
import com.webtoapp.core.stats.AppHealthRecord
import com.webtoapp.core.stats.AppUsageStatsDao

@Database(
    entities = [WebApp::class, AppCategory::class, AppUsageStats::class, AppHealthRecord::class],
    version = 50,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun webAppDao(): WebAppDao
    internal abstract fun projectPackageDao(): ProjectPackageDao
    abstract fun pluginProjectDao(): PluginProjectDao
    abstract fun appCategoryDao(): AppCategoryDao
    abstract fun appUsageStatsDao(): AppUsageStatsDao

    companion object {
        private const val DATABASE_NAME = "webtoapp.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        fun closeDatabase() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }

        private fun rebuildWebAppsTable(
            db: SupportSQLiteDatabase,
            createTableSql: String,
            columnNames: String,
            postSql: List<String> = emptyList()
        ) {
            db.execSQL(createTableSql)
            db.execSQL("INSERT INTO web_apps_new ($columnNames) SELECT $columnNames FROM web_apps")
            db.execSQL("DROP TABLE web_apps")
            db.execSQL("ALTER TABLE web_apps_new RENAME TO web_apps")
            postSql.forEach { db.execSQL(it) }
        }

        private fun createAddColumnMigration(
            startVersion: Int,
            endVersion: Int,
            columnName: String,
            columnType: String = "TEXT",
            defaultValue: String = "NULL"
        ): Migration {
            return object : Migration(startVersion, endVersion) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    try {
                        db.execSQL("ALTER TABLE web_apps ADD COLUMN $columnName $columnType DEFAULT $defaultValue")
                    } catch (e: Exception) {

                        AppLogger.w("AppDatabase", "Migration $startVersion->$endVersion skipping: ${e.message}")
                    }
                }
            }
        }

        private val MIGRATION_11_12 = createAddColumnMigration(11, 12, "autoStartConfig")
        private val MIGRATION_10_12 = createAddColumnMigration(10, 12, "autoStartConfig")
        private val MIGRATION_9_12 = createAddColumnMigration(9, 12, "autoStartConfig")
        private val MIGRATION_8_12 = createAddColumnMigration(8, 12, "autoStartConfig")

        private val MIGRATION_12_13 = createAddColumnMigration(12, 13, "forcedRunConfig")

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN blackTechConfig TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 13->14 blackTechConfig skipping: ${e.message}")
                }
                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN disguiseConfig TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 13->14 disguiseConfig skipping: ${e.message}")
                }
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {

                try {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS app_categories (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            icon TEXT NOT NULL DEFAULT '📁',
                            color TEXT NOT NULL DEFAULT '#6200EE',
                            sortOrder INTEGER NOT NULL DEFAULT 0,
                            createdAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent())
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 14->15 creating app_categories skipping: ${e.message}")
                }

                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN categoryId INTEGER DEFAULT NULL")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 14->15 categoryId skipping: ${e.message}")
                }
            }
        }
        private val MIGRATION_11_13 = object : Migration(11, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN autoStartConfig TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 11->13 autoStartConfig skipping: ${e.message}")
                }
                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN forcedRunConfig TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 11->13 forcedRunConfig skipping: ${e.message}")
                }
            }
        }
        private val MIGRATION_10_13 = object : Migration(10, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN autoStartConfig TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 10->13 autoStartConfig skipping: ${e.message}")
                }
                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN forcedRunConfig TEXT DEFAULT NULL")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 10->13 forcedRunConfig skipping: ${e.message}")
                }
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 15->16: no schema changes")
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 16->17: dropping browser-extension fields")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS web_apps_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        url TEXT NOT NULL,
                        iconPath TEXT,
                        packageName TEXT,
                        appType TEXT NOT NULL DEFAULT 'WEB',
                        mediaConfig TEXT,
                        galleryConfig TEXT,
                        htmlConfig TEXT,
                        activationEnabled INTEGER NOT NULL DEFAULT 0,
                        activationCodes TEXT NOT NULL DEFAULT '[]',
                        activationCodeList TEXT NOT NULL DEFAULT '[]',
                        activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                        isActivated INTEGER NOT NULL DEFAULT 0,
                        adsEnabled INTEGER NOT NULL DEFAULT 0,
                        adConfig TEXT,
                        announcementEnabled INTEGER NOT NULL DEFAULT 0,
                        announcement TEXT,
                        adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                        adBlockRules TEXT NOT NULL DEFAULT '[]',
                        webViewConfig TEXT NOT NULL,
                        splashEnabled INTEGER NOT NULL DEFAULT 0,
                        splashConfig TEXT,
                        bgmEnabled INTEGER NOT NULL DEFAULT 0,
                        bgmConfig TEXT,
                        apkExportConfig TEXT,
                        themeType TEXT NOT NULL DEFAULT 'AURORA',
                        translateEnabled INTEGER NOT NULL DEFAULT 0,
                        translateConfig TEXT,
                        extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                        userscriptEnabled INTEGER NOT NULL DEFAULT 0,
                        userscriptIds TEXT NOT NULL DEFAULT '[]',
                        autoStartConfig TEXT,
                        forcedRunConfig TEXT,
                        blackTechConfig TEXT,
                        disguiseConfig TEXT,
                        categoryId INTEGER,
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())

                db.execSQL("""
                    INSERT INTO web_apps_new (
                        id, name, url, iconPath, packageName, appType,
                        mediaConfig, galleryConfig, htmlConfig,
                        activationEnabled, activationCodes, activationCodeList, activationRequireEveryTime, isActivated,
                        adsEnabled, adConfig,
                        announcementEnabled, announcement,
                        adBlockEnabled, adBlockRules,
                        webViewConfig,
                        splashEnabled, splashConfig,
                        bgmEnabled, bgmConfig,
                        apkExportConfig, themeType,
                        translateEnabled, translateConfig,
                        extensionModuleIds,
                        userscriptEnabled, userscriptIds,
                        autoStartConfig, forcedRunConfig,
                        blackTechConfig, disguiseConfig,
                        categoryId, createdAt, updatedAt
                    )
                    SELECT
                        id, name, url, iconPath, packageName, appType,
                        mediaConfig, galleryConfig, htmlConfig,
                        activationEnabled, activationCodes, activationCodeList, activationRequireEveryTime, isActivated,
                        adsEnabled, adConfig,
                        announcementEnabled, announcement,
                        adBlockEnabled, adBlockRules,
                        webViewConfig,
                        splashEnabled, splashConfig,
                        bgmEnabled, bgmConfig,
                        apkExportConfig, themeType,
                        translateEnabled, translateConfig,
                        extensionModuleIds,
                        userscriptEnabled, userscriptIds,
                        autoStartConfig, forcedRunConfig,
                        blackTechConfig, disguiseConfig,
                        categoryId, createdAt, updatedAt
                    FROM web_apps
                """.trimIndent())

                db.execSQL("DROP TABLE web_apps")

                db.execSQL("ALTER TABLE web_apps_new RENAME TO web_apps")

                AppLogger.i("AppDatabase", "Migration 16->17 complete")
            }
        }

        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 17->18: dropping userscript fields")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS web_apps_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        url TEXT NOT NULL,
                        iconPath TEXT,
                        packageName TEXT,
                        appType TEXT NOT NULL DEFAULT 'WEB',
                        mediaConfig TEXT,
                        galleryConfig TEXT,
                        htmlConfig TEXT,
                        activationEnabled INTEGER NOT NULL DEFAULT 0,
                        activationCodes TEXT NOT NULL DEFAULT '[]',
                        activationCodeList TEXT NOT NULL DEFAULT '[]',
                        activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                        isActivated INTEGER NOT NULL DEFAULT 0,
                        adsEnabled INTEGER NOT NULL DEFAULT 0,
                        adConfig TEXT,
                        announcementEnabled INTEGER NOT NULL DEFAULT 0,
                        announcement TEXT,
                        adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                        adBlockRules TEXT NOT NULL DEFAULT '[]',
                        webViewConfig TEXT NOT NULL,
                        splashEnabled INTEGER NOT NULL DEFAULT 0,
                        splashConfig TEXT,
                        bgmEnabled INTEGER NOT NULL DEFAULT 0,
                        bgmConfig TEXT,
                        apkExportConfig TEXT,
                        themeType TEXT NOT NULL DEFAULT 'AURORA',
                        translateEnabled INTEGER NOT NULL DEFAULT 0,
                        translateConfig TEXT,
                        extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                        autoStartConfig TEXT,
                        forcedRunConfig TEXT,
                        blackTechConfig TEXT,
                        disguiseConfig TEXT,
                        categoryId INTEGER,
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent())

                db.execSQL("""
                    INSERT INTO web_apps_new (
                        id, name, url, iconPath, packageName, appType,
                        mediaConfig, galleryConfig, htmlConfig,
                        activationEnabled, activationCodes, activationCodeList, activationRequireEveryTime, isActivated,
                        adsEnabled, adConfig,
                        announcementEnabled, announcement,
                        adBlockEnabled, adBlockRules,
                        webViewConfig,
                        splashEnabled, splashConfig,
                        bgmEnabled, bgmConfig,
                        apkExportConfig, themeType,
                        translateEnabled, translateConfig,
                        extensionModuleIds,
                        autoStartConfig, forcedRunConfig,
                        blackTechConfig, disguiseConfig,
                        categoryId, createdAt, updatedAt
                    )
                    SELECT
                        id, name, url, iconPath, packageName, appType,
                        mediaConfig, galleryConfig, htmlConfig,
                        activationEnabled, activationCodes, activationCodeList, activationRequireEveryTime, isActivated,
                        adsEnabled, adConfig,
                        announcementEnabled, announcement,
                        adBlockEnabled, adBlockRules,
                        webViewConfig,
                        splashEnabled, splashConfig,
                        bgmEnabled, bgmConfig,
                        apkExportConfig, themeType,
                        translateEnabled, translateConfig,
                        extensionModuleIds,
                        autoStartConfig, forcedRunConfig,
                        blackTechConfig, disguiseConfig,
                        categoryId, createdAt, updatedAt
                    FROM web_apps
                """.trimIndent())

                db.execSQL("DROP TABLE web_apps")

                db.execSQL("ALTER TABLE web_apps_new RENAME TO web_apps")

                AppLogger.i("AppDatabase", "Migration 17->18 complete")
            }
        }

        private val MIGRATION_18_19 = createAddColumnMigration(18, 19, "activationDialogConfig")

        private val MIGRATION_19_20 = createAddColumnMigration(19, 20, "extensionFabIcon")

        private val MIGRATION_21_22 = createAddColumnMigration(21, 22, "wordpressConfig")

        private val MIGRATION_22_23 = createAddColumnMigration(22, 23, "nodejsConfig")

        private val MIGRATION_23_24 = createAddColumnMigration(23, 24, "phpAppConfig")

        private val MIGRATION_24_25 = createAddColumnMigration(24, 25, "pythonAppConfig")

        private val MIGRATION_25_26 = createAddColumnMigration(25, 26, "goAppConfig")

        private val MIGRATION_26_27 = createAddColumnMigration(26, 27, "docsSiteConfig")

        private val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 28->29: adding usage-stats and health-check tables")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS app_usage_stats (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        appId INTEGER NOT NULL,
                        launchCount INTEGER NOT NULL DEFAULT 0,
                        totalUsageMs INTEGER NOT NULL DEFAULT 0,
                        lastUsedAt INTEGER NOT NULL DEFAULT 0,
                        lastSessionDurationMs INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY (appId) REFERENCES web_apps(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_app_usage_stats_appId ON app_usage_stats(appId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_app_usage_stats_lastUsedAt ON app_usage_stats(lastUsedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_app_usage_stats_launchCount ON app_usage_stats(launchCount)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS app_health_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        appId INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        status TEXT NOT NULL DEFAULT 'UNKNOWN',
                        responseTimeMs INTEGER NOT NULL DEFAULT 0,
                        httpStatusCode INTEGER NOT NULL DEFAULT 0,
                        errorMessage TEXT,
                        checkedAt INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY (appId) REFERENCES web_apps(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_app_health_records_appId ON app_health_records(appId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_app_health_records_checkedAt ON app_health_records(checkedAt)")

                AppLogger.i("AppDatabase", "Migration 28->29 complete")
            }
        }

        private val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 29->30: no schema changes")
            }
        }

        private val MIGRATION_30_31 = createAddColumnMigration(30, 31, "multiWebConfig")

        private val MIGRATION_31_32 = createAddColumnMigration(31, 32, "browserDisguiseConfig")

        private val MIGRATION_32_33 = createAddColumnMigration(32, 33, "deviceDisguiseConfig")

        private val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 33->34: adding extensionEnabled field")
                try {
                    db.execSQL("ALTER TABLE web_apps ADD COLUMN extensionEnabled INTEGER NOT NULL DEFAULT 0")

                    db.execSQL("UPDATE web_apps SET extensionEnabled = 1 WHERE extensionModuleIds != '[]' AND extensionModuleIds != ''")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 33->34 extensionEnabled skipping: ${e.message}")
                }
            }
        }

        private val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 34->35: adding web_apps indices")
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 34->35 appType+url index skipped: ${e.message}")
                }
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 34->35 appType+iconPath+url index skipped: ${e.message}")
                }
            }
        }

        private val MIGRATION_35_36_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodes, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig, forcedRunConfig,
            blackTechConfig, disguiseConfig, browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_35_36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 35->36: rebuilding web_apps table to match current local schema")
                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """
                        CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodes TEXT NOT NULL DEFAULT '[]',
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            forcedRunConfig TEXT,
                            blackTechConfig TEXT,
                            disguiseConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent(),
                    columnNames = MIGRATION_35_36_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_36_37_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig, forcedRunConfig,
            blackTechConfig, disguiseConfig, browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_36_37 = object : Migration(36, 37) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 36->37: dropping dead activationCodes column")
                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """
                        CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            forcedRunConfig TEXT,
                            blackTechConfig TEXT,
                            disguiseConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent(),
                    columnNames = MIGRATION_36_37_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_37_38 = createAddColumnMigration(37, 38, "activationRemoteConfig")

        private val MIGRATION_38_39_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules, adBlockSubscriptions,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig, forcedRunConfig,
            blackTechConfig, disguiseConfig, browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig, activationRemoteConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_38_39_SELECT = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules, '[]',
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig, forcedRunConfig,
            blackTechConfig, disguiseConfig, browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig, activationRemoteConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_38_39 = object : Migration(38, 39) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 38->39: adding adBlockSubscriptions column")
                val createTableSql = """
                    CREATE TABLE IF NOT EXISTS web_apps_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        url TEXT NOT NULL,
                        iconPath TEXT,
                        packageName TEXT,
                        appType TEXT NOT NULL DEFAULT 'WEB',
                        mediaConfig TEXT,
                        galleryConfig TEXT,
                        htmlConfig TEXT,
                        wordpressConfig TEXT,
                        nodejsConfig TEXT,
                        phpAppConfig TEXT,
                        pythonAppConfig TEXT,
                        goAppConfig TEXT,
                        multiWebConfig TEXT,
                        activationEnabled INTEGER NOT NULL DEFAULT 0,
                        activationCodeList TEXT NOT NULL DEFAULT '[]',
                        activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                        isActivated INTEGER NOT NULL DEFAULT 0,
                        adsEnabled INTEGER NOT NULL DEFAULT 0,
                        adConfig TEXT,
                        announcementEnabled INTEGER NOT NULL DEFAULT 0,
                        announcement TEXT,
                        adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                        adBlockRules TEXT NOT NULL DEFAULT '[]',
                        adBlockSubscriptions TEXT NOT NULL DEFAULT '[]',
                        webViewConfig TEXT NOT NULL,
                        splashEnabled INTEGER NOT NULL DEFAULT 0,
                        splashConfig TEXT,
                        bgmEnabled INTEGER NOT NULL DEFAULT 0,
                        bgmConfig TEXT,
                        apkExportConfig TEXT,
                        themeType TEXT NOT NULL DEFAULT 'AURORA',
                        translateEnabled INTEGER NOT NULL DEFAULT 0,
                        translateConfig TEXT,
                        extensionEnabled INTEGER NOT NULL DEFAULT 0,
                        extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                        extensionFabIcon TEXT,
                        autoStartConfig TEXT,
                        forcedRunConfig TEXT,
                        blackTechConfig TEXT,
                        disguiseConfig TEXT,
                        browserDisguiseConfig TEXT,
                        deviceDisguiseConfig TEXT,
                        activationDialogConfig TEXT,
                        activationRemoteConfig TEXT,
                        categoryId INTEGER,
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                """.trimIndent()
                db.execSQL(createTableSql)
                db.execSQL("INSERT INTO web_apps_new ($MIGRATION_38_39_COLUMNS) SELECT $MIGRATION_38_39_SELECT FROM web_apps")
                db.execSQL("DROP TABLE web_apps")
                db.execSQL("ALTER TABLE web_apps_new RENAME TO web_apps")
                listOf(
                    "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                    "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                    "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                    "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                    "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                ).forEach { db.execSQL(it) }
            }
        }

        private val MIGRATION_39_40 = object : Migration(39, 40) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 39->40: rebuilding web_apps to fix adBlockSubscriptions column def")
                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """
                        CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            adBlockSubscriptions TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            forcedRunConfig TEXT,
                            blackTechConfig TEXT,
                            disguiseConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            activationRemoteConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent(),
                    columnNames = MIGRATION_38_39_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_40_41_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules, adBlockSubscriptions,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig, forcedRunConfig,
            disguiseConfig, browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig, activationRemoteConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_40_41 = object : Migration(40, 41) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 40->41: rebuilding web_apps to drop blackTechConfig (BlackTech feature removed)")
                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """
                        CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            adBlockSubscriptions TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            forcedRunConfig TEXT,
                            disguiseConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            activationRemoteConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent(),
                    columnNames = MIGRATION_40_41_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_41_42_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules, adBlockSubscriptions,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig,
            disguiseConfig, browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig, activationRemoteConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_41_42 = object : Migration(41, 42) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 41->42: rebuilding web_apps to drop forcedRunConfig (Forced Run feature removed)")
                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """
                        CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            adBlockSubscriptions TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            disguiseConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            activationRemoteConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent(),
                    columnNames = MIGRATION_41_42_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_42_43_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules, adBlockSubscriptions,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig,
            browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig, activationRemoteConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_42_43 = object : Migration(42, 43) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 42->43: rebuilding web_apps to drop disguiseConfig (Icon & App feature removed)")
                rebuildWebAppsTable(                    db = db,
                    createTableSql = """
                        CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            adBlockSubscriptions TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            activationRemoteConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent(),
                    columnNames = MIGRATION_42_43_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_45_46 = object : Migration(45, 46) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.addHomeSortIndex()
            }
        }

        private val MIGRATION_46_47_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig, multiWebConfig,
            activationEnabled, activationCodeList, activationRequireEveryTime, isActivated,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules, adBlockSubscriptions,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionEnabled, extensionModuleIds, extensionFabIcon,
            autoStartConfig,
            browserDisguiseConfig, deviceDisguiseConfig,
            activationDialogConfig, activationRemoteConfig,
            categoryId, createdAt, updatedAt, homeSortIndex
        """.trimIndent()

        internal val MIGRATION_46_47 = object : Migration(46, 47) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 46->47: rebuilding web_apps to drop adsEnabled/adConfig (AdMob removed)")
                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            adBlockSubscriptions TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            activationRemoteConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0,
                            homeSortIndex INTEGER NOT NULL DEFAULT 0
                        )""".trimIndent(),
                    columnNames = MIGRATION_46_47_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_43_44 =
            createAddColumnMigration(43, 44, "appLockConfig")

        private val MIGRATION_44_45 = object : Migration(44, 45) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 44->45: rebuilding web_apps to drop appLockConfig (App Lock removed)")
                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            multiWebConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            adBlockSubscriptions TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionEnabled INTEGER NOT NULL DEFAULT 0,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            browserDisguiseConfig TEXT,
                            deviceDisguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            activationRemoteConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )""".trimIndent(),
                    columnNames = MIGRATION_42_43_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )
            }
        }

        private val MIGRATION_27_28_COLUMNS = """
            id, name, url, iconPath, packageName, appType,
            mediaConfig, galleryConfig, htmlConfig,
            wordpressConfig, nodejsConfig, phpAppConfig, pythonAppConfig, goAppConfig,
            activationEnabled, activationCodes, activationCodeList, activationRequireEveryTime, isActivated,
            adsEnabled, adConfig,
            announcementEnabled, announcement,
            adBlockEnabled, adBlockRules,
            webViewConfig,
            splashEnabled, splashConfig,
            bgmEnabled, bgmConfig,
            apkExportConfig, themeType,
            translateEnabled, translateConfig,
            extensionModuleIds, extensionFabIcon,
            autoStartConfig, forcedRunConfig,
            blackTechConfig, disguiseConfig,
            activationDialogConfig,
            categoryId, createdAt, updatedAt
        """.trimIndent()

        private val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                AppLogger.i("AppDatabase", "Migration 27->28: dropping docsSiteConfig field")

                rebuildWebAppsTable(
                    db = db,
                    createTableSql = """
                        CREATE TABLE IF NOT EXISTS web_apps_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            iconPath TEXT,
                            packageName TEXT,
                            appType TEXT NOT NULL DEFAULT 'WEB',
                            mediaConfig TEXT,
                            galleryConfig TEXT,
                            htmlConfig TEXT,
                            wordpressConfig TEXT,
                            nodejsConfig TEXT,
                            phpAppConfig TEXT,
                            pythonAppConfig TEXT,
                            goAppConfig TEXT,
                            activationEnabled INTEGER NOT NULL DEFAULT 0,
                            activationCodes TEXT NOT NULL DEFAULT '[]',
                            activationCodeList TEXT NOT NULL DEFAULT '[]',
                            activationRequireEveryTime INTEGER NOT NULL DEFAULT 0,
                            isActivated INTEGER NOT NULL DEFAULT 0,
                            adsEnabled INTEGER NOT NULL DEFAULT 0,
                            adConfig TEXT,
                            announcementEnabled INTEGER NOT NULL DEFAULT 0,
                            announcement TEXT,
                            adBlockEnabled INTEGER NOT NULL DEFAULT 0,
                            adBlockRules TEXT NOT NULL DEFAULT '[]',
                            webViewConfig TEXT NOT NULL,
                            splashEnabled INTEGER NOT NULL DEFAULT 0,
                            splashConfig TEXT,
                            bgmEnabled INTEGER NOT NULL DEFAULT 0,
                            bgmConfig TEXT,
                            apkExportConfig TEXT,
                            themeType TEXT NOT NULL DEFAULT 'AURORA',
                            translateEnabled INTEGER NOT NULL DEFAULT 0,
                            translateConfig TEXT,
                            extensionModuleIds TEXT NOT NULL DEFAULT '[]',
                            extensionFabIcon TEXT,
                            autoStartConfig TEXT,
                            forcedRunConfig TEXT,
                            blackTechConfig TEXT,
                            disguiseConfig TEXT,
                            activationDialogConfig TEXT,
                            categoryId INTEGER,
                            createdAt INTEGER NOT NULL DEFAULT 0,
                            updatedAt INTEGER NOT NULL DEFAULT 0
                        )
                    """.trimIndent(),
                    columnNames = MIGRATION_27_28_COLUMNS,
                    postSql = listOf(
                        "CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)",
                        "CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)"
                    )
                )

                AppLogger.i("AppDatabase", "Migration 27->28 complete")
            }
        }

        private val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_web_apps_updatedAt ON web_apps(updatedAt)")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 20->21 updatedAt index skipped: ${e.message}")
                }
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_web_apps_categoryId ON web_apps(categoryId)")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 20->21 categoryId index skipped: ${e.message}")
                }
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_web_apps_isActivated ON web_apps(isActivated)")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 20->21 isActivated index skipped: ${e.message}")
                }
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_web_apps_appType_url ON web_apps(appType, url)")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 20->21 appType+url index skipped: ${e.message}")
                }
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_web_apps_appType_iconPath_url ON web_apps(appType, iconPath, url)")
                } catch (e: Exception) {
                    AppLogger.w("AppDatabase", "Migration 20->21 appType+iconPath+url index skipped: ${e.message}")
                }
            }
        }

        private val MIGRATION_47_48 = object : Migration(47, 48) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_usage_stats ADD COLUMN daily TEXT")
            }
        }

        private val MIGRATION_48_49 = object : Migration(48, 49) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_health_records ADD COLUMN siteId TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX index_app_health_records_appId_siteId_checkedAt ON app_health_records(appId, siteId, checkedAt)")
            }
        }

        internal val MIGRATION_49_50 = object : Migration(49, 50) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE web_apps ADD COLUMN entryId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE web_apps ADD COLUMN entrySigner TEXT")
                db.execSQL("UPDATE web_apps SET entryId = lower(hex(randomblob(16)))")
            }
        }

        private fun buildDatabase(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .enableMultiInstanceInvalidation()
                .addMigrations(
                    MIGRATION_8_12,
                    MIGRATION_9_12,
                    MIGRATION_10_12,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_11_13,
                    MIGRATION_10_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                    MIGRATION_16_17,
                    MIGRATION_17_18,
                    MIGRATION_18_19,
                    MIGRATION_19_20,
                    MIGRATION_20_21,
                    MIGRATION_21_22,
                    MIGRATION_22_23,
                    MIGRATION_23_24,
                    MIGRATION_24_25,
                    MIGRATION_25_26,
                    MIGRATION_26_27,
                    MIGRATION_27_28,
                    MIGRATION_28_29,
                    MIGRATION_29_30,
                    MIGRATION_30_31,
                    MIGRATION_31_32,
                    MIGRATION_32_33,
                    MIGRATION_33_34,
                    MIGRATION_34_35,
                    MIGRATION_35_36,
                    MIGRATION_36_37,
                    MIGRATION_37_38,
                    MIGRATION_38_39,
                    MIGRATION_39_40,
                    MIGRATION_40_41,
                    MIGRATION_41_42,
                    MIGRATION_42_43,
                    MIGRATION_43_44,
                    MIGRATION_44_45,
                    MIGRATION_45_46,
                    MIGRATION_46_47,
                    MIGRATION_47_48,
                    MIGRATION_48_49,
                    MIGRATION_49_50
                )
                .fallbackToDestructiveMigrationOnDowngrade()
                .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6, 7)
                .build()
        }
    }
}

internal fun SupportSQLiteDatabase.addHomeSortIndex() {
    execSQL("ALTER TABLE web_apps ADD COLUMN homeSortIndex INTEGER NOT NULL DEFAULT 0")
    val cursor = query("SELECT id FROM web_apps ORDER BY updatedAt DESC, id DESC")
    try {
        var index = 0
        while (cursor.moveToNext()) {
            val id = cursor.getLong(0)
            execSQL("UPDATE web_apps SET homeSortIndex = $index WHERE id = $id")
            index++
        }
    } finally {
        cursor.close()
    }
}
