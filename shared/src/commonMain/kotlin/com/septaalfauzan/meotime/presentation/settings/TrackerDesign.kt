package com.septaalfauzan.meotime.presentation.settings

enum class TrackerDesign(val code: String) {
    PILL("pill"),
    CUTOUT("cutout");

    companion object {
        fun fromCode(code: String?): TrackerDesign = when (code) {
            CUTOUT.code -> CUTOUT
            else -> PILL
        }
    }
}
