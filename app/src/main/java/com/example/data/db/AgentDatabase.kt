package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        ProviderConnectionEntity::class,
        ImageServiceEntity::class,
        SttServiceEntity::class,
        VisionServiceEntity::class,
        TaskEntity::class,
        TaskStepEntity::class,
        MemoryEntity::class,
        AuditLogEntity::class,
        UsageLedgerEntity::class,
        GrantedFolderEntity::class,
        ResearchCacheEntity::class,
        ScheduledTaskEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AgentDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun providerDao(): ProviderDao
    abstract fun imageServiceDao(): ImageServiceDao
    abstract fun sttServiceDao(): SttServiceDao
    abstract fun visionServiceDao(): VisionServiceDao
    abstract fun taskDao(): TaskDao
    abstract fun memoryDao(): MemoryDao
    abstract fun governanceDao(): GovernanceDao

    companion object {
        @Volatile
        private var INSTANCE: AgentDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN originalPrompt TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN checkpointJson TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE tasks ADD COLUMN lastCheckpointAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE task_steps ADD COLUMN callId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE task_steps ADD COLUMN providerCallId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE task_steps ADD COLUMN modelOutputPayload TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS image_services (
                        id TEXT NOT NULL PRIMARY KEY,
                        serviceType TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        encryptedApiKey TEXT NOT NULL,
                        maskedApiKey TEXT NOT NULL,
                        baseUrl TEXT NOT NULL,
                        customEndpointPath TEXT NOT NULL DEFAULT 'images/generations',
                        defaultModelId TEXT NOT NULL,
                        isDefault INTEGER NOT NULL DEFAULT 0,
                        connectionStatus TEXT NOT NULL DEFAULT 'NOT_CONFIGURED',
                        lastVerifiedAt INTEGER DEFAULT NULL,
                        availableModelsJson TEXT NOT NULL DEFAULT '[]',
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN sessionType TEXT NOT NULL DEFAULT 'STANDARD'")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stt_services (
                        id TEXT NOT NULL PRIMARY KEY,
                        serviceType TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        encryptedApiKey TEXT NOT NULL,
                        maskedApiKey TEXT NOT NULL,
                        baseUrl TEXT NOT NULL,
                        customEndpointPath TEXT NOT NULL DEFAULT 'audio/transcriptions',
                        defaultModelId TEXT NOT NULL,
                        isDefault INTEGER NOT NULL DEFAULT 0,
                        connectionStatus TEXT NOT NULL DEFAULT 'NOT_CONFIGURED',
                        lastVerifiedAt INTEGER DEFAULT NULL,
                        availableModelsJson TEXT NOT NULL DEFAULT '[]',
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vision_services (
                        id TEXT NOT NULL PRIMARY KEY,
                        serviceType TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        encryptedApiKey TEXT NOT NULL,
                        maskedApiKey TEXT NOT NULL,
                        baseUrl TEXT NOT NULL,
                        customEndpointPath TEXT NOT NULL DEFAULT 'chat/completions',
                        defaultModelId TEXT NOT NULL,
                        isDefault INTEGER NOT NULL DEFAULT 0,
                        connectionStatus TEXT NOT NULL DEFAULT 'NOT_CONFIGURED',
                        lastVerifiedAt INTEGER DEFAULT NULL,
                        availableModelsJson TEXT NOT NULL DEFAULT '[]',
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE usage_ledger ADD COLUMN agentType TEXT NOT NULL DEFAULT 'CHAT'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_usage_ledger_agentType ON usage_ledger(agentType)")
                db.execSQL(
                    """
                    UPDATE usage_ledger
                    SET agentType = COALESCE(
                        (
                            SELECT CASE c.sessionType
                                WHEN 'ACCESSIBILITY' THEN 'SCREEN_AGENT'
                                WHEN 'VIDEO_AGENT' THEN 'VIDEO_AGENT'
                                WHEN 'APP_AGENT' THEN 'APP_AGENT'
                                ELSE 'CHAT'
                            END
                            FROM conversations c
                            WHERE c.id = usage_ledger.conversationId
                        ),
                        'CHAT'
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AgentDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AgentDatabase::class.java,
                    "my_personal_agent.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
