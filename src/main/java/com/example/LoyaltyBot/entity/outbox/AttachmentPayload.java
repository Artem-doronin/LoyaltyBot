package com.example.LoyaltyBot.entity.outbox;

import com.example.LoyaltyBot.config.s3.S3ObjectRef;
import com.example.LoyaltyBot.entity.campaigns.AttachmentType;

public record AttachmentPayload(
        String fileId,
        String fileUrl,
        S3ObjectRef s3Object,
        AttachmentType type,
        Integer sortOrder
) {}