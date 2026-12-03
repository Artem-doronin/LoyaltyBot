package com.example.LoyaltyBot.outbox;

import com.example.LoyaltyBot.config.s3.S3ObjectRef;
import com.example.LoyaltyBot.entity.Client;
import com.example.LoyaltyBot.entity.campaigns.AttachmentType;
import com.example.LoyaltyBot.entity.outbox.AttachmentPayload;
import com.example.LoyaltyBot.entity.outbox.OutboxMessage;
import com.example.LoyaltyBot.exception.TelegramOutboxException;
import com.example.LoyaltyBot.repository.ClientRepository;
import com.example.LoyaltyBot.service.S3Service;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendAudio;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMediaGroup;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.methods.send.SendVideo;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.media.InputMedia;
import org.telegram.telegrambots.meta.api.objects.media.InputMediaDocument;
import org.telegram.telegrambots.meta.api.objects.media.InputMediaPhoto;
import org.telegram.telegrambots.meta.api.objects.media.InputMediaVideo;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "outbox.sender.type", havingValue = "telegram")
public class TelegramOutboxSender implements OutboxSender {

    private static final int MEDIA_GROUP_MAX = 10;
    private static final int URL_CONNECT_TIMEOUT_MS = 10_000;
    private static final int URL_READ_TIMEOUT_MS = 30_000;

    private final ClientRepository clientRepository;
    private final TelegramClient telegramClient;
    private final S3Service s3Service;

    @Override
    public void send(OutboxMessage outboxMessage) {
        Client client = clientRepository.findById(outboxMessage.getClientId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Client not found: " + outboxMessage.getClientId()));

        try {
            List<AttachmentPayload> attachments = outboxMessage.getAttachments();
            if (attachments == null || attachments.isEmpty()) {
                sendText(client, outboxMessage.getPayload());
            } else {
                sendWithAttachments(client, outboxMessage.getPayload(), attachments);
            }
            log.info("Message sent to chatId={}, executionId={}",
                    client.getChatId(), outboxMessage.getCampaignExecutionId());
        } catch (TelegramApiException e) {
            throw new TelegramOutboxException(
                    "Failed to send message to chatId=" + client.getChatId(), e);
        }
    }

    private void sendText(Client client, String text) throws TelegramApiException {
        SendMessage message = SendMessage.builder()
                .chatId(client.getChatId().toString())
                .text(text)
                .build();
        telegramClient.execute(message);
    }

    private void sendWithAttachments(Client client, String text,
                                     List<AttachmentPayload> attachments) throws TelegramApiException {
        String chatId = client.getChatId().toString();

        List<AttachmentPayload> sorted = new ArrayList<>(attachments);
        sorted.sort(Comparator.comparing(
                a -> a.sortOrder() != null ? a.sortOrder() : Integer.MAX_VALUE));

        List<AttachmentPayload> groupable = new ArrayList<>();
        List<AttachmentPayload> audios = new ArrayList<>();

        for (AttachmentPayload a : sorted) {
            if (a.type() == AttachmentType.AUDIO) {
                audios.add(a);
            } else {
                groupable.add(a);
            }
        }

        sendGroupable(chatId, groupable);
        sendAudios(chatId, audios);
        sendText(client, text);
    }

    private void sendGroupable(String chatId,
                               List<AttachmentPayload> groupable) throws TelegramApiException {
        // Если среди groupable есть хотя бы один S3-объект — не собираем группу,
        // отправляем всё по одному через sendSingleMedia (он умеет S3).
        boolean hasS3 = groupable.stream().anyMatch(a -> a.s3Object() != null);
        if (hasS3) {
            for (AttachmentPayload a : groupable) {
                sendSingleMedia(chatId, a);
            }
            return;
        }

        for (int i = 0; i < groupable.size(); i += MEDIA_GROUP_MAX) {
            List<AttachmentPayload> chunk = groupable.subList(
                    i, Math.min(i + MEDIA_GROUP_MAX, groupable.size()));

            if (chunk.size() == 1) {
                sendSingleMedia(chatId, chunk.get(0));
            } else {
                sendMediaGroup(chatId, chunk);
            }
        }
    }

    private void sendSingleMedia(String chatId,
                                 AttachmentPayload attachment) throws TelegramApiException {
        InputFile file = toInputFile(attachment);

        switch (attachment.type()) {
            case IMAGE -> telegramClient.execute(
                    SendPhoto.builder().chatId(chatId).photo(file).build());
            case VIDEO -> telegramClient.execute(
                    SendVideo.builder().chatId(chatId).video(file).build());
            case DOCUMENT -> telegramClient.execute(
                    SendDocument.builder().chatId(chatId).document(file).build());
            case AUDIO -> throw new IllegalStateException(
                    "AUDIO should be sent via sendAudios, not sendSingleMedia");
        }
    }

    private void sendMediaGroup(String chatId,
                                List<AttachmentPayload> chunk) throws TelegramApiException {
        List<InputMedia> medias = new ArrayList<>();
        for (AttachmentPayload a : chunk) {
            medias.add(toInputMedia(a));
        }
        SendMediaGroup group = SendMediaGroup.builder()
                .chatId(chatId)
                .medias(medias)
                .build();
        telegramClient.execute(group);
    }

    private void sendAudios(String chatId,
                            List<AttachmentPayload> audios) throws TelegramApiException {
        for (AttachmentPayload a : audios) {
            InputFile file = toInputFile(a);
            telegramClient.execute(
                    SendAudio.builder().chatId(chatId).audio(file).build());
        }
    }

    // ---------- Медиа-референсы ----------

    private InputFile toInputFile(AttachmentPayload a) {
        if (a.fileId() != null && !a.fileId().isBlank()) {
            return new InputFile(a.fileId());
        }
        if (a.fileUrl() != null && !a.fileUrl().isBlank()) {
            return downloadFromUrl(a);
        }
        if (a.s3Object() != null) {
            return downloadFromS3(a);
        }
        throw new IllegalArgumentException(
                "Attachment has neither fileId, fileUrl nor s3Object: sortOrder=" + a.sortOrder());
    }

    private InputMedia toInputMedia(AttachmentPayload a) {
        String mediaRef = resolveMediaRef(a);
        return switch (a.type()) {
            case IMAGE -> InputMediaPhoto.builder().media(mediaRef).build();
            case VIDEO -> InputMediaVideo.builder().media(mediaRef).build();
            case DOCUMENT -> InputMediaDocument.builder().media(mediaRef).build();
            case AUDIO -> throw new IllegalStateException(
                    "AUDIO is not supported in media groups");
        };
    }

    private String resolveMediaRef(AttachmentPayload a) {
        if (a.fileId() != null && !a.fileId().isBlank()) {
            return a.fileId();
        }
        if (a.fileUrl() != null && !a.fileUrl().isBlank()) {
            return a.fileUrl();
        }
        throw new IllegalStateException(
                "S3 attachment reached toInputMedia (should be sent one-by-one)");
    }

    private InputFile downloadFromUrl(AttachmentPayload a) {
        try {
            URL url = new URL(a.fileUrl());
            URLConnection conn = url.openConnection();
            conn.setConnectTimeout(URL_CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(URL_READ_TIMEOUT_MS);
            byte[] bytes;
            try (InputStream in = conn.getInputStream()) {
                bytes = in.readAllBytes();
            }
            String fileName = extractFileName(url, a);
            return new InputFile(new ByteArrayInputStream(bytes), fileName);
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    "Failed to open fileUrl: " + a.fileUrl(), e);
        }
    }

    private InputFile downloadFromS3(AttachmentPayload a) {
        try {
            S3ObjectRef ref = a.s3Object();
            byte[] bytes = s3Service.readObject(ref);
            String fileName = extractS3FileName(ref, a);
            return new InputFile(new ByteArrayInputStream(bytes), fileName);
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    "Failed to read S3 object: " + a.s3Object(), e);
        }
    }

    private String extractFileName(URL url, AttachmentPayload a) {
        String path = url.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (name.isBlank() || !name.contains(".")) {
            return "file_" + a.sortOrder() + "." + extensionFor(a.type());
        }
        return name;
    }

    private String extractS3FileName(S3ObjectRef ref, AttachmentPayload a) {
        String key = ref.key;
        String name = key.substring(key.lastIndexOf('/') + 1);
        if (name.isBlank() || !name.contains(".")) {
            return "file_" + a.sortOrder() + "." + extensionFor(a.type());
        }
        return name;
    }

    private String extensionFor(AttachmentType type) {
        return switch (type) {
            case IMAGE -> "jpg";
            case VIDEO -> "mp4";
            case DOCUMENT -> "pdf";
            case AUDIO -> "mp3";
        };
    }
}