package com.example.LoyaltyBot.dto.campaign;

import com.example.LoyaltyBot.entity.campaigns.AudienceParams;
import com.example.LoyaltyBot.entity.campaigns.AudienceType;
import com.example.LoyaltyBot.entity.campaigns.Channel;
import com.example.LoyaltyBot.entity.campaigns.ScheduleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class CampaignFormDto {

    private Long id;

    @NotBlank(message = "Название обязательно")
    @Size(max = 255)
    private String name;

    @NotNull(message = "Тип расписания обязателен")
    private ScheduleType scheduleType;

    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private LocalDateTime sendAt;
    private String cronExpression;

    @NotNull(message = "Тип аудитории обязателен")
    private AudienceType audienceType;

    private AudienceParams audienceParams;

    @NotBlank(message = "Текст сообщения обязателен")
    @Size(max = 4000)
    private String messageText;

    @NotNull(message = "Канал обязателен")
    private Channel channel;

    private List<AttachmentFormDto> attachments = new ArrayList<>();

    private String attachmentsJson;

    private String audienceParamsJson;
}