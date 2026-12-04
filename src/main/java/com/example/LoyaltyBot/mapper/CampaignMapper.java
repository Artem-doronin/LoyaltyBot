package com.example.LoyaltyBot.mapper;

import com.example.LoyaltyBot.dto.campaign.AttachmentFormDto;
import com.example.LoyaltyBot.dto.campaign.CampaignListItemDto;
import com.example.LoyaltyBot.entity.campaigns.Campaign;
import com.example.LoyaltyBot.entity.campaigns.CampaignAttachment;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface CampaignMapper {

    CampaignListItemDto toListItem(Campaign campaign);

    AttachmentFormDto toAttachmentForm(CampaignAttachment attachment);
}