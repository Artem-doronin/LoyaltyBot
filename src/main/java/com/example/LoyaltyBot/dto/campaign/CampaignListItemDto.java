package com.example.LoyaltyBot.dto.campaign;

import com.example.LoyaltyBot.entity.campaigns.AudienceType;
import com.example.LoyaltyBot.entity.campaigns.CampaignStatus;
import com.example.LoyaltyBot.entity.campaigns.ScheduleType;

import java.time.Instant;

public record CampaignListItemDto(
        Long id,
        String name,
        CampaignStatus status,
        ScheduleType scheduleType,
        Instant sendAt,
        String cronExpression,
        AudienceType audienceType,
        Instant createdAt
) {}