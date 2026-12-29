package com.hrportal.service;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.Http;
import io.minio.ListObjectsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveBucketArgs;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.messages.Item;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@ApplicationScoped
public class ObjectStorageService {

    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    @Inject
    MinioClient minioClient;

    @ConfigProperty(name = "minio.bucket-name")
    String bucketName;

    @ConfigProperty(
            name = "app.file.encryption.key",
            defaultValue = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    )
    String encryptionKeyHex;

    @PostConstruct
    void ensureBucketExists() {
        try {
            boolean exists = minioClient.bucketExists(
                    BucketExistsArgs.builder().bucket(bucketName).build()
            );
            if (!exists) {
                minioClient.makeBucket(
                        MakeBucketArgs.builder().bucket(bucketName).build()
                );
            }

            // Migrate all objects from legacy 'hr-attendance' bucket to 'hr-portal' and remove legacy bucket
            String legacyBucket = "hr-attendance";
            if (!legacyBucket.equals(bucketName) && minioClient.bucketExists(
                    BucketExistsArgs.builder().bucket(legacyBucket).build())) {
                Iterable<Result<Item>> results = minioClient.listObjects(
                        ListObjectsArgs.builder().bucket(legacyBucket).recursive(true).build()
                );
                for (Result<Item> result : results) {
                    Item item = result.get();
                    if (!item.isDir()) {
                        try (InputStream is = minioClient.getObject(
                                GetObjectArgs.builder()
                                        .bucket(legacyBucket)
                                        .object(item.objectName())
                                        .build()
                        )) {
                            minioClient.putObject(
                                    PutObjectArgs.builder()
                                            .bucket(bucketName)
                                            .object(item.objectName())
                                            .stream(is, item.size(), -1L)
                                            .build()
                            );
                        }
                        minioClient.removeObject(
                                RemoveObjectArgs.builder()
                                        .bucket(legacyBucket)
                                        .object(item.objectName())
                                        .build()
                        );
                    }
                }
                minioClient.removeBucket(
                        RemoveBucketArgs.builder().bucket(legacyBucket).build()
                );
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize MinIO bucket: " + bucketName, e);
        }
    }

    public String uploadFile(String folder, String originalFileName, InputStream inputStream, long size, String contentType) {
        return uploadFile(folder, originalFileName, inputStream, size, contentType, false);
    }

    public String uploadFile(
            String folder,
            String originalFileName,
            InputStream inputStream,
            long size,
            String contentType,
            boolean encrypted) {
        try {
            String safeName = originalFileName.replaceAll("[^a-zA-Z0-9._-]", "_");
            String objectKey = folder + "/" + LocalDate.now() + "/" + UUID.randomUUID() + "_" + safeName;

            InputStream streamToUpload = inputStream;
            long sizeToUpload = size;

            if (encrypted) {
                byte[] encryptedBytes = inputStream.readAllBytes();
                byte[] decryptedBytes = decryptAesGcm(encryptedBytes);
                streamToUpload = new ByteArrayInputStream(decryptedBytes);
                sizeToUpload = decryptedBytes.length;
            }

            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectKey)
                            .stream(streamToUpload, sizeToUpload, -1L)
                            .contentType(contentType != null ? contentType : "application/octet-stream")
                            .build()
            );
            return objectKey;
        } catch (Exception e) {
            throw new RuntimeException("Failed to upload file to MinIO: " + e.getMessage(), e);
        }
    }

    private byte[] decryptAesGcm(byte[] combined) throws Exception {
        if (combined == null || combined.length <= GCM_IV_LENGTH) {
            throw new IllegalArgumentException("Invalid encrypted file payload");
        }
        byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_LENGTH);
        byte[] cipherText = Arrays.copyOfRange(combined, GCM_IV_LENGTH, combined.length);
        byte[] keyBytes = HexFormat.of().parseHex(encryptionKeyHex.trim());

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
        return cipher.doFinal(cipherText);
    }

    public String getPresignedUrl(String objectKey) {
        try {
            return minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Http.Method.GET)
                            .bucket(bucketName)
                            .object(objectKey)
                            .expiry(1, TimeUnit.HOURS)
                            .build()
            );
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate presigned URL", e);
        }
    }

    public void deleteFile(String objectKey) {
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectKey)
                            .build()
            );
        } catch (Exception e) {
            throw new RuntimeException("Failed to delete file from MinIO", e);
        }
    }
}
