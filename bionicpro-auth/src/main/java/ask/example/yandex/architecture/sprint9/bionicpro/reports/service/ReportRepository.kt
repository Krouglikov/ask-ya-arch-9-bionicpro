package ask.example.yandex.architecture.sprint9.bionicpro.reports.service

import ask.example.yandex.architecture.sprint9.bionicpro.reports.entity.ReportEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ReportRepository : JpaRepository<ReportEntity, Long> {
    fun findByClientId(clientId: Int): List<ReportEntity>
    fun findByClientIdAndDate(clientId: Int, date: java.time.LocalDate): List<ReportEntity>
}