package ask.example.yandex.architecture.sprint9.bionicpro.reports.entity

import jakarta.persistence.*
import java.time.LocalDate

@Entity
@Table(name = "etl_metadata")
data class EtlMetadata(
    @Id
    val id: Long = 1,
    val lastProcessedDate: LocalDate
)