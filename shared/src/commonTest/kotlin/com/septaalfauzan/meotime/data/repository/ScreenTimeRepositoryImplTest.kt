package com.septaalfauzan.meotime.data.repository

import com.septaalfauzan.meotime.data.local.DailyUsageDao
import com.septaalfauzan.meotime.data.local.HourlyUsageDao
import com.septaalfauzan.meotime.data.local.MonitoredAppDao
import com.septaalfauzan.meotime.data.local.SyncStateDao
import com.septaalfauzan.meotime.data.local.TodayKey
import com.septaalfauzan.meotime.data.local.entity.DailyUsageEntity
import com.septaalfauzan.meotime.data.local.entity.HourlyUsageEntity
import com.septaalfauzan.meotime.data.local.entity.MonitoredAppEntity
import com.septaalfauzan.meotime.data.local.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ScreenTimeRepositoryImplTest {

    @Test
    fun newMonitoredAppDefaultsOverlayEnabledAndPersistsToggle() = runTest {
        val monitoredAppDao = FakeMonitoredAppDao()
        val repo = ScreenTimeRepositoryImpl(
            monitoredAppDao = monitoredAppDao,
            dailyUsageDao = FakeDailyUsageDao(),
            hourlyUsageDao = FakeHourlyUsageDao(),
            syncStateDao = FakeSyncStateDao(),
            todayKey = FakeTodayKey(),
        )

        val added = repo.addMonitoredApp("com.example.app", "Example", 30)
        assertTrue(added)

        val inserted = repo.getMonitoredApp("com.example.app")
        assertNotNull(inserted)
        assertTrue(inserted.overlayEnabled)

        repo.setAppOverlayEnabled("com.example.app", false)

        val updated = repo.getMonitoredApp("com.example.app")
        assertNotNull(updated)
        assertEquals(false, updated.overlayEnabled)
    }
}

private class FakeTodayKey : TodayKey {
    override fun todayIso(): String = "2026-12-09"
    override fun dateFlow(): Flow<String> = flowOf("2026-12-09")
}

private class FakeMonitoredAppDao : MonitoredAppDao {
    private val apps = mutableListOf<MonitoredAppEntity>()
    private var nextId = 1L

    override suspend fun insert(app: MonitoredAppEntity): Long {
        if (apps.any { it.packageName == app.packageName }) return -1L
        val row = app.copy(id = nextId++)
        apps += row
        return row.id
    }

    override suspend fun update(app: MonitoredAppEntity) {
        val index = apps.indexOfFirst { it.packageName == app.packageName }
        if (index >= 0) apps[index] = app
    }

    override fun observeAll(): Flow<List<MonitoredAppEntity>> = MutableStateFlow(apps.toList())

    override suspend fun getByPackage(packageName: String): MonitoredAppEntity? =
        apps.firstOrNull { it.packageName == packageName }

    override suspend fun deleteByPackage(packageName: String) {
        apps.removeAll { it.packageName == packageName }
    }

    override suspend fun setEnabled(packageName: String, enabled: Boolean, updatedAt: Long) {
        mutate(packageName) { it.copy(enabled = enabled, updatedAt = updatedAt) }
    }

    override suspend fun updateLimit(packageName: String, limit: Int, updatedAt: Long) {
        mutate(packageName) {
            it.copy(
                dailyLimitMinutes = limit,
                usesWeeklyLimits = false,
                mondayLimitMinutes = limit,
                tuesdayLimitMinutes = limit,
                wednesdayLimitMinutes = limit,
                thursdayLimitMinutes = limit,
                fridayLimitMinutes = limit,
                saturdayLimitMinutes = limit,
                sundayLimitMinutes = limit,
                updatedAt = updatedAt,
            )
        }
    }

    override suspend fun updateWeeklyLimits(
        packageName: String,
        monday: Int?,
        tuesday: Int?,
        wednesday: Int?,
        thursday: Int?,
        friday: Int?,
        saturday: Int?,
        sunday: Int?,
        updatedAt: Long,
    ) {
        mutate(packageName) {
            it.copy(
                usesWeeklyLimits = true,
                mondayLimitMinutes = monday,
                tuesdayLimitMinutes = tuesday,
                wednesdayLimitMinutes = wednesday,
                thursdayLimitMinutes = thursday,
                fridayLimitMinutes = friday,
                saturdayLimitMinutes = saturday,
                sundayLimitMinutes = sunday,
                updatedAt = updatedAt,
            )
        }
    }

    override suspend fun setOverlayEnabled(packageName: String, enabled: Boolean, updatedAt: Long) {
        mutate(packageName) { it.copy(overlayEnabled = enabled, updatedAt = updatedAt) }
    }

    private fun mutate(packageName: String, transform: (MonitoredAppEntity) -> MonitoredAppEntity) {
        val index = apps.indexOfFirst { it.packageName == packageName }
        if (index >= 0) apps[index] = transform(apps[index])
    }
}

private class FakeDailyUsageDao : DailyUsageDao {
    override suspend fun getUsageSeconds(packageName: String, date: String): Long? = null
    override suspend fun insertOrIgnore(usage: DailyUsageEntity): Long = 1L
    override suspend fun addDeltaSeconds(packageName: String, date: String, delta: Long, updatedAt: Long) {}
    override fun observeForDate(date: String): Flow<List<DailyUsageEntity>> = flowOf(emptyList())
    override fun observeForRange(startDate: String, endDate: String): Flow<List<DailyUsageEntity>> = flowOf(emptyList())
    override suspend fun deleteBefore(date: String) {}
}

private class FakeHourlyUsageDao : HourlyUsageDao {
    override fun observeForDate(date: String): Flow<List<HourlyUsageEntity>> = flowOf(emptyList())
    override suspend fun addDelta(packageName: String, date: String, hour: Int, delta: Long, updatedAt: Long) {}
    override suspend fun insertIfAbsent(usage: HourlyUsageEntity): Long = 1L
    override suspend fun addDailyDelta(packageName: String, date: String, delta: Long, updatedAt: Long) {}
    override suspend fun insertDailyIfAbsent(usage: DailyUsageEntity): Long = 1L
    override suspend fun deleteHourlyBefore(date: String) {}
    override suspend fun deleteDailyBefore(date: String) {}
}

private class FakeSyncStateDao : SyncStateDao {
    private val values = mutableMapOf<String, String>()
    override suspend fun get(key: String): String? = values[key]
    override fun observe(key: String): Flow<SyncStateEntity?> = MutableStateFlow(values[key]?.let { SyncStateEntity(key, it) })
    override suspend fun put(state: SyncStateEntity) { values[state.key] = state.value }
}
