package com.pulselens.heartratemonitor.domain.model

enum class SignalQualityCategory(val displayName: String) {
    POOR("Poor"),
    FAIR("Fair"),
    GOOD("Good");

    companion object {
        fun fromStored(value: String): SignalQualityCategory =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) || it.displayName.equals(value, ignoreCase = true) }
                ?: POOR
    }
}
