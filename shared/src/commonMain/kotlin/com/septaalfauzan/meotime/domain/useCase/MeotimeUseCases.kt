package com.septaalfauzan.meotime.domain.useCase

import com.septaalfauzan.meotime.data.local.TodayKey
import com.septaalfauzan.meotime.data.repository.ScreenTimeRepository
import com.septaalfauzan.meotime.domain.model.DailyUsagePoint
import com.septaalfauzan.meotime.domain.model.HourlyUsagePoint
import com.septaalfauzan.meotime.domain.model.MonitoredApp
import com.septaalfauzan.meotime.domain.model.WeeklyLimits
import com.septaalfauzan.meotime.presentation.settings.TrackerDesign
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

class MeotimeUseCases(
    private val repository: ScreenTimeRepository,
    private val todayKey: TodayKey,
) {
    fun observeMonitoredApps(): Flow<List<MonitoredApp>> = repository.observeMonitoredApps()

    fun observeToday(): Flow<LocalDate> =
        todayKey.dateFlow().map { LocalDate.parse(it) }

    fun observeOnboardingComplete(): Flow<Boolean> =
        repository.observeSyncValue("onboardingComplete").map { it == "true" }

    fun observeAppLanguage(): Flow<String> =
        repository.observeSyncValue("appLanguage").map { it ?: "en" }

    suspend fun setAppLanguage(code: String) {
        repository.putSyncValue("appLanguage", code)
    }

    fun observeTrackerDesign(): Flow<TrackerDesign> =
        repository.observeSyncValue("trackerDesign").map { TrackerDesign.fromCode(it) }

    suspend fun setTrackerDesign(design: TrackerDesign) {
        repository.putSyncValue("trackerDesign", design.code)
    }

    suspend fun addMonitoredApp(
        packageName: String,
        appName: String,
        dailyLimitMinutes: Int,
    ): Boolean = repository.addMonitoredApp(packageName, appName, dailyLimitMinutes)

    suspend fun addMonitoredAppWithWeeklyLimits(
        packageName: String,
        appName: String,
        weeklyLimits: WeeklyLimits,
    ): Boolean = repository.addMonitoredAppWithWeeklyLimits(packageName, appName, weeklyLimits)

    suspend fun updateWeeklyLimits(packageName: String, weeklyLimits: WeeklyLimits) =
        repository.updateWeeklyLimits(packageName, weeklyLimits)

    suspend fun updateDailyLimit(packageName: String, dailyLimitMinutes: Int) =
        repository.updateDailyLimit(packageName, dailyLimitMinutes)

    suspend fun setMonitoringEnabled(packageName: String, enabled: Boolean) =
        repository.setMonitoringEnabled(packageName, enabled)

    suspend fun setAppOverlayEnabled(packageName: String, enabled: Boolean) =
        repository.setAppOverlayEnabled(packageName, enabled)

    suspend fun removeMonitoredApp(packageName: String) =
        repository.removeMonitoredApp(packageName)

    suspend fun getMonitoredApp(packageName: String): MonitoredApp? =
        repository.getMonitoredApp(packageName)

    suspend fun getTodayUsageSeconds(packageName: String): Long =
        repository.getTodayUsageSeconds(packageName, todayKey.todayIso())

    suspend fun today(): LocalDate = LocalDate.parse(todayKey.todayIso())

    fun observeDailyUsage(startDate: LocalDate, endDate: LocalDate): Flow<List<DailyUsagePoint>> =
        repository.observeDailyUsage(startDate, endDate)

    fun observeHourlyUsage(date: LocalDate): Flow<List<HourlyUsagePoint>> =
        repository.observeHourlyUsage(date)

    suspend fun putSyncValue(key: String, value: String) =
        repository.putSyncValue(key, value)
}
