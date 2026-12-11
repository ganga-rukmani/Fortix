package com.example.fortix.storage;

import io.minio.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;

@Configuration
public class MinioConfig {

    @Bean
    MinioClient minioClient(@Value("${app.minio.url}") String url,
                            @Value("${app.minio.user}") String user,
                            @Value("${app.minio.password}") String password) {
        return MinioClient.builder().endpoint(url).credentials(user, password).build();
    }

    @Bean
    CommandLineRunner createBucket(MinioClient minio,
                                   @Value("${app.minio.bucket}") String bucket) {
        return args -> {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
        };
    }
}