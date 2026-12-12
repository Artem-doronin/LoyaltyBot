package com.example.LoyaltyBot.controller;

import com.example.LoyaltyBot.config.s3.S3ClientProps;
import com.example.LoyaltyBot.config.s3.S3ObjectRef;
import com.example.LoyaltyBot.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/campaigns")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class CampaignAdminRestController {

    private final S3Service s3Service;
    private final S3ClientProps s3Props;

    @PostMapping(value = "/attachments/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public S3ObjectRef uploadAttachment(@RequestParam("file") MultipartFile file) throws IOException {
        String originalName = file.getOriginalFilename();
        String key = "campaigns/" + UUID.randomUUID() + "_"
                + (originalName != null ? originalName : "file");

        s3Service.persistObject(s3Props.getBucket(), key, file.getBytes());

        return s3Service.findObject(s3Props.getBucket(), key)
                .orElseThrow(() -> new IllegalStateException("Uploaded object not found: " + key));
    }
}