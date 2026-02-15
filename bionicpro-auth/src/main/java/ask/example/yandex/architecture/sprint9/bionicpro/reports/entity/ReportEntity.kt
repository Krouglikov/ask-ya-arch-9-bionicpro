package ask.example.yandex.architecture.sprint9.bionicpro.reports.entity

import jakarta.persistence.*
import java.time.LocalDate
import java.time.LocalDateTime

@Entity
@Table(name = "reporting_mart")
data class ReportEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    val clientId: Int,
    val date: LocalDate,

    val totalUsage: Int?,
    val avgBattery: Float?,
    val stepsTotal: Int?,
    val errorCount: Int?,
    val sessionsCount: Int?,
    val lastFirmware: String?,

    val fullName: String?,
    val age: Int?,
    val gender: String?,
    val region: String?,
    val registrationDate: LocalDate?,
    val prostheticModel: String?,

    val createdAt: LocalDateTime = LocalDateTime.now()
)