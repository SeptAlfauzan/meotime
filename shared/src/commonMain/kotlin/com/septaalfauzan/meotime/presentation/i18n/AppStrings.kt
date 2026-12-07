package com.septaalfauzan.meotime.presentation.i18n

data class AppStrings(
    // Common
    val appName: String,
    val back: String,
    val retry: String,
    val save: String,
    val cancel: String,
    val continueLabel: String,
    val selected: String,

    // Dashboard
    val dashboardTitle: String,
    val addApp: String,
    val noMonitoredApps: String,
    val addYourFirstApp: String,
    val couldntLoadApps: String,
    val tryAgain: String,

    // Add app
    val addAnAppTitle: String,
    val searchApps: String,
    val noAppsMatch: (String) -> String,
    val noAppsToMonitor: String,
    val nothingLeftToAdd: String,

    // App settings
    val changeDailyLimit: String,
    val monitoring: String,
    val removeFromMyApps: String,
    val keepIt: String,

    // Limit / time picker
    val backToMyApps: String,
    val couldntOpenApp: String,
    val goBack: String,
    val couldntReadApp: String,

    // Onboarding
    val checkPermissions: String,
    val grant: String,

    // Settings
    val settingsTitle: String,
    val usageOverlaySection: String,
    val usageOverlayTitle: String,
    val usageOverlayDescription: String,
    val languageSection: String,
    val languageEnglish: String,
    val languageIndonesian: String,
    val versionLabel: String,
)

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.EN -> englishStrings
    AppLanguage.ID -> indonesianStrings
}

private val englishStrings = AppStrings(
    appName = "MeoTime",
    back = "Back",
    retry = "Retry",
    save = "Save",
    cancel = "Cancel",
    continueLabel = "Continue",
    selected = "Selected",

    dashboardTitle = "Meotime",
    addApp = "Add app",
    noMonitoredApps = "No monitored apps",
    addYourFirstApp = "Add your first app",
    couldntLoadApps = "Couldn't load your apps",
    tryAgain = "Try again",

    addAnAppTitle = "Add an app",
    searchApps = "Search apps",
    noAppsMatch = { query -> "No apps match \"$query\"" },
    noAppsToMonitor = "No apps to monitor",
    nothingLeftToAdd = "Nothing left to add",

    changeDailyLimit = "Change daily limit",
    monitoring = "Monitoring",
    removeFromMyApps = "Remove from my apps",
    keepIt = "Keep it",

    backToMyApps = "Back to my apps",
    couldntOpenApp = "Couldn't open this app",
    goBack = "Go back",
    couldntReadApp = "Couldn't read this app",

    checkPermissions = "Check permissions",
    grant = "Grant",

    settingsTitle = "Settings",
    usageOverlaySection = "USAGE OVERLAY",
    usageOverlayTitle = "Usage overlay",
    usageOverlayDescription = "Show a live usage timer while a monitored app is open.",
    languageSection = "LANGUAGE",
    languageEnglish = "English",
    languageIndonesian = "Bahasa Indonesia",
    versionLabel = "Version 1.0.0",
)

private val indonesianStrings = AppStrings(
    appName = "MeoTime",
    back = "Kembali",
    retry = "Coba lagi",
    save = "Simpan",
    cancel = "Batal",
    continueLabel = "Lanjut",
    selected = "Dipilih",

    dashboardTitle = "Meotime",
    addApp = "Tambah aplikasi",
    noMonitoredApps = "Belum ada aplikasi dipantau",
    addYourFirstApp = "Tambahkan aplikasi pertamamu",
    couldntLoadApps = "Tidak bisa memuat aplikasi",
    tryAgain = "Coba lagi",

    addAnAppTitle = "Tambah aplikasi",
    searchApps = "Cari aplikasi",
    noAppsMatch = { query -> "Tidak ada aplikasi yang cocok dengan \"$query\"" },
    noAppsToMonitor = "Tidak ada aplikasi untuk dipantau",
    nothingLeftToAdd = "Tidak ada lagi yang bisa ditambahkan",

    changeDailyLimit = "Ubah batas harian",
    monitoring = "Pemantauan",
    removeFromMyApps = "Hapus dari aplikasi saya",
    keepIt = "Biarkan",

    backToMyApps = "Kembali ke aplikasi saya",
    couldntOpenApp = "Tidak bisa membuka aplikasi ini",
    goBack = "Kembali",
    couldntReadApp = "Tidak bisa membaca aplikasi ini",

    checkPermissions = "Periksa izin",
    grant = "Izinkan",

    settingsTitle = "Pengaturan",
    usageOverlaySection = "OVERLAY PENGGUNAAN",
    usageOverlayTitle = "Overlay penggunaan",
    usageOverlayDescription = "Tampilkan timer penggunaan langsung saat aplikasi yang dipantau dibuka.",
    languageSection = "BAHASA",
    languageEnglish = "English",
    languageIndonesian = "Bahasa Indonesia",
    versionLabel = "Versi 1.0.0",
)
