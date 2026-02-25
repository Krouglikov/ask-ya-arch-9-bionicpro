package ask.example.yandex.architecture.sprint9.bionicpro.reports.service

import io.awspring.cloud.s3.S3Resource
import io.awspring.cloud.s3.S3Template
import org.springframework.stereotype.Service
import org.springframework.beans.factory.annotation.Value

@Service
class S3Service(
    private val s3Template: S3Template,
    @Value("\${cloud.aws.s3.bucket-name}") private val bucketName: String,
) {

    fun upload(key: String, content: String) {
        s3Template.store(bucketName, key, content)
    }

    fun download(key: String): S3Resource {
        return s3Template.download(bucketName, key)
    }

    fun delete(key: String) {
        s3Template.deleteObject(bucketName, key)
    }

    fun exists(reportKey: String): Boolean {
        return s3Template.objectExists(bucketName,reportKey)
    }
}


