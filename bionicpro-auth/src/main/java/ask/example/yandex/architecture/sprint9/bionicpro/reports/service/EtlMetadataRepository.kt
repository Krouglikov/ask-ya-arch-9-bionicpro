package ask.example.yandex.architecture.sprint9.bionicpro.reports.service

import ask.example.yandex.architecture.sprint9.bionicpro.reports.entity.EtlMetadata
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface EtlMetadataRepository : JpaRepository<EtlMetadata, Long> {
    fun findFirstByOrderByIdDesc(): EtlMetadata?
}