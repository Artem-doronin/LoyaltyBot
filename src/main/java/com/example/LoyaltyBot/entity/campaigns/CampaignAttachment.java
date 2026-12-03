package com.example.LoyaltyBot.entity.campaigns;

import com.example.LoyaltyBot.config.s3.S3ObjectRef;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@Entity
@Table(name = "campaign_attachments")
public class CampaignAttachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long campaignMessageId;
    private String fileUrl;
    private String fileId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private S3ObjectRef s3Object;

    @Enumerated(EnumType.STRING)
    private AttachmentType type;
    private Integer sortOrder;
}
