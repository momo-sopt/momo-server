package com.momo.server.domain.chatmessage.entity;

import com.momo.server.domain.chatroom.entity.ChatRoom;
import com.momo.server.domain.partymembership.entity.PartyMembership;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(
        name = "chat_messages",
        check = {
                @CheckConstraint(constraint = "char_length(body) BETWEEN 1 AND 500"),
                @CheckConstraint(constraint = """
                        (type = 'SYSTEM' AND sender_membership_id IS NULL AND client_message_id IS NULL)
                        OR (type = 'TEXT' AND sender_membership_id IS NOT NULL AND client_message_id IS NOT NULL)
                        """)
        },
        uniqueConstraints = @UniqueConstraint(
                name = "chat_messages_sender_membership_id_client_message_id_idx",
                columnNames = {"sender_membership_id", "client_message_id"}
        ),
        indexes = {
                @Index(name = "chat_messages_room_id_id_idx", columnList = "room_id, id"),
                @Index(name = "chat_messages_room_id_sent_at_id_idx", columnList = "room_id, sent_at, id")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "room_id", nullable = false)
    private ChatRoom room;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "sender_membership_id")
    private PartyMembership senderMembership;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private MessageType type;

    @Column(name = "client_message_id", length = 128)
    private String clientMessageId;

    @Column(nullable = false, length = 500)
    private String body;

    @CreationTimestamp
    @ColumnDefault("now()")
    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    public ChatMessage(
            ChatRoom room,
            PartyMembership senderMembership,
            MessageType type,
            String clientMessageId,
            String body
    ) {
        this.room = room;
        this.senderMembership = senderMembership;
        this.type = type;
        this.clientMessageId = clientMessageId;
        this.body = body;
    }
}
