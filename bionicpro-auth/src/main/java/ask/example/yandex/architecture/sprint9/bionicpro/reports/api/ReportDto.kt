package ask.example.yandex.architecture.sprint9.bionicpro.reports.api

import java.time.LocalDate

data class ReportDto(
    val clientId: Int,
    val date: LocalDate,
    val totalUsageSeconds: Int?,
    val averageBattery: Float?,
    val totalSteps: Int?,
    val errorCount: Int?,
    val sessionCount: Int?,
    val lastFirmware: String?,
    val fullName: String?,
    val age: Int?,
    val gender: String?,
    val region: String?,
    val registrationDate: LocalDate?,
    val prostheticModel: String?
) {
}