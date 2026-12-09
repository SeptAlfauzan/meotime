package com.septaalfauzan.meotime.data.local

/**
 * v1 -> v2: `daily_usage.usageMinutes` became `usageSeconds`.
 *
 * The table is rebuilt rather than altered because `minSdk` is 28 and `ALTER TABLE ... DROP
 * COLUMN` needs SQLite 3.35, which is API 30. Existing rows are multiplied by 60 so a user
 * upgrading mid-day keeps the usage they have already accrued against today's limits — the
 * alternative, a destructive migration, would cost them their monitored apps too, since they
 * live in another table this migration does not touch.
 *
 * Registered on both platforms in `createMeotimeDatabase`. An unregistered migration is not a
 * no-op: Room falls back to dropping every table.
 *
 * The statements, not the `Migration`, are what lives here: Room's `migrate` takes a
 * `SupportSQLiteDatabase` on Android and an `SQLiteConnection` on native, so the object cannot
 * be common. Both platforms take a plain `String` statement, which is the only thing these need
 * in common — but on Android `execSQL` is a member of `SupportSQLiteDatabase` while on native it
 * is an *extension* in package `androidx.sqlite`, so the native shell needs
 * `import androidx.sqlite.execSQL` or `execSQL` does not resolve.
 */
internal val MIGRATION_1_2_SQL: List<String> = listOf(
    """
    CREATE TABLE IF NOT EXISTS `daily_usage_new` (
      `packageName` TEXT NOT NULL,
      `date` TEXT NOT NULL,
      `usageSeconds` INTEGER NOT NULL,
      `updatedAt` INTEGER NOT NULL,
      PRIMARY KEY(`packageName`, `date`)
    )
    """.trimIndent(),
    """
    INSERT OR REPLACE INTO `daily_usage_new`
      (`packageName`, `date`, `usageSeconds`, `updatedAt`)
    SELECT `packageName`, `date`, `usageMinutes` * 60, `updatedAt` FROM `daily_usage`
    """.trimIndent(),
    "DROP TABLE `daily_usage`",
    "ALTER TABLE `daily_usage_new` RENAME TO `daily_usage`",
)

/**
 * v2 -> v3: add hourly buckets. Existing daily totals are untouched because they remain the
 * authoritative source for limits and for days recorded before hourly history existed.
 */
internal val MIGRATION_2_3_SQL: List<String> = listOf(
    """
    CREATE TABLE IF NOT EXISTS `hourly_usage` (
      `packageName` TEXT NOT NULL,
      `date` TEXT NOT NULL,
      `hour` INTEGER NOT NULL,
      `usageSeconds` INTEGER NOT NULL,
      `updatedAt` INTEGER NOT NULL,
      PRIMARY KEY(`packageName`, `date`, `hour`)
    )
    """.trimIndent(),
    """
    CREATE INDEX IF NOT EXISTS `index_hourly_usage_date`
      ON `hourly_usage` (`date`)
    """.trimIndent(),
)

/**
 * v3 -> v4: weekly schedule columns on `monitored_apps`.
 *
 * `usesWeeklyLimits` is the explicit marker — `ALTER TABLE` cannot set a default that depends on
 * existing rows, so every row starts false and the UPDATE below backfills the seven weekday
 * columns with the user's existing `dailyLimitMinutes`. `dailyLimitMinutes` keeps that value as
 * the authority for Free rows: those users get no weekly limits, and the backfilled weekdays are
 * inert data the repository maps into [com.septaalfauzan.meotime.domain.model.WeeklyLimits] but
 * that never overrides their daily limit. The weekday columns start `NULL` (no limit) and the
 * UPDATE writes the user's existing `dailyLimitMinutes` into each of them — every limit the app
 * ever wrote went through the domain clamp, so this is never zero.
 */
internal val MIGRATION_3_4_SQL: List<String> = listOf(
    "ALTER TABLE `monitored_apps` ADD COLUMN `usesWeeklyLimits` INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE `monitored_apps` ADD COLUMN `mondayLimitMinutes` INTEGER",
    "ALTER TABLE `monitored_apps` ADD COLUMN `tuesdayLimitMinutes` INTEGER",
    "ALTER TABLE `monitored_apps` ADD COLUMN `wednesdayLimitMinutes` INTEGER",
    "ALTER TABLE `monitored_apps` ADD COLUMN `thursdayLimitMinutes` INTEGER",
    "ALTER TABLE `monitored_apps` ADD COLUMN `fridayLimitMinutes` INTEGER",
    "ALTER TABLE `monitored_apps` ADD COLUMN `saturdayLimitMinutes` INTEGER",
    "ALTER TABLE `monitored_apps` ADD COLUMN `sundayLimitMinutes` INTEGER",
    """
    UPDATE `monitored_apps`
    SET `mondayLimitMinutes` = `dailyLimitMinutes`,
        `tuesdayLimitMinutes` = `dailyLimitMinutes`,
        `wednesdayLimitMinutes` = `dailyLimitMinutes`,
        `thursdayLimitMinutes` = `dailyLimitMinutes`,
        `fridayLimitMinutes` = `dailyLimitMinutes`,
        `saturdayLimitMinutes` = `dailyLimitMinutes`,
        `sundayLimitMinutes` = `dailyLimitMinutes`
    """.trimIndent(),
)

/**
 * v4 -> v5: per-app usage-overlay toggle.
 *
 * `overlayEnabled` defaults to 1 so existing monitored apps keep showing the usage-tracker pill
 * (same as before this column existed). No backfill beyond the column default is needed.
 */
internal val MIGRATION_4_5_SQL: List<String> = listOf(
    "ALTER TABLE `monitored_apps` ADD COLUMN `overlayEnabled` INTEGER NOT NULL DEFAULT 1",
)
