package com.learnhub.community.messaging;

import com.learnhub.community.model.Badge;
import com.learnhub.community.model.UserBadge;
import com.learnhub.community.repository.BadgeRepository;
import com.learnhub.community.repository.UserBadgeRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class CommunityEventConsumerTest {

    @Test
    void awardsBadgeByTriggerEventWhenOnlyUserIdReceived() {
        BadgeRepository badgeRepository = mock(BadgeRepository.class);
        UserBadgeRepository userBadgeRepository = mock(UserBadgeRepository.class);

        Badge badge = new Badge();
        badge.setId("bdg_1");
        badge.setCode("AWD_ARCHITECT");
        badge.setName("Architecte AWD");
        badge.setTriggerEvent("CertificateIssued");

        when(badgeRepository.findByTriggerEvent("CertificateIssued")).thenReturn(List.of(badge));
        when(userBadgeRepository.existsByUserIdAndBadgeId("usr_2", "bdg_1")).thenReturn(false);

        CommunityEventConsumer consumer = new CommunityEventConsumer(badgeRepository, userBadgeRepository);
        consumer.recevoirCertificatEmis("usr_2");

        ArgumentCaptor<UserBadge> captor = ArgumentCaptor.forClass(UserBadge.class);
        verify(userBadgeRepository).save(captor.capture());
        assertEquals("usr_2", captor.getValue().getUserId());
        assertEquals("bdg_1", captor.getValue().getBadgeId());
        assertEquals("RABBITMQ", captor.getValue().getSource());
    }

    @Test
    void skipsDuplicateBadgeWhenAlreadyAwarded() {
        BadgeRepository badgeRepository = mock(BadgeRepository.class);
        UserBadgeRepository userBadgeRepository = mock(UserBadgeRepository.class);

        Badge badge = new Badge();
        badge.setId("bdg_1");
        badge.setCode("AWD_ARCHITECT");
        badge.setName("Architecte AWD");

        when(badgeRepository.findByCode("AWD_ARCHITECT")).thenReturn(Optional.of(badge));
        when(userBadgeRepository.existsByUserIdAndBadgeId("usr_1", "bdg_1")).thenReturn(true);

        CommunityEventConsumer consumer = new CommunityEventConsumer(badgeRepository, userBadgeRepository);
        consumer.recevoirCertificatEmis("usr_1:AWD_ARCHITECT");

        verify(userBadgeRepository, never()).save(any());
    }
}
