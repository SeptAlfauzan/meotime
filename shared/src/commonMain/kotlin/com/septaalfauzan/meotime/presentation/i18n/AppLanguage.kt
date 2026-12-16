package com.septaalfauzan.meotime.presentation.i18n

enum class AppLanguage(val code: String) {
    EN("en"),
    ID("id");

    companion object {
        fun fromCode(code: String?): AppLanguage = when (code) {
            ID.code -> ID
            else -> EN
        }
    }
}
