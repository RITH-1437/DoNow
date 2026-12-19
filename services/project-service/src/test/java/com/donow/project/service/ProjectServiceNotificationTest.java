package com.donow.project.service;

import com.donow.project.dto.ProjectMemberView;
import com.donow.project.entity.Project;
import com.donow.project.entity.ProjectMember;
import com.donow.project.repository.ProjectMemberRepository;
import com.donow.project.repository.ProjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectServiceNotificationTest {

    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final ProjectMemberRepository memberRepository = mock(ProjectMemberRepository.class);
    private final ProjectNotificationClient notificationClient = mock(ProjectNotificationClient.class);
    private ProjectService service;

    @BeforeEach
    void setUp() {
        service = new ProjectService(projectRepository, memberRepository, notificationClient);
        when(memberRepository.save(any(ProjectMember.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void addingMemberEmitsProjectMemberAddedNotification() {
        UUID actor = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Project project = new Project(UUID.randomUUID(), actor, "Launch Q1", null, "#84CC16");
        when(projectRepository.findByIdAndOwnerId(project.getId(), actor)).thenReturn(Optional.of(project));
        when(memberRepository.findByProjectIdAndUserId(project.getId(), member)).thenReturn(Optional.empty());

        ProjectMemberView saved = service.addMember(actor, project.getId(), member);

        assertThat(saved.userId()).isEqualTo(member);
        verify(notificationClient).notifyMemberAdded(member, actor, project.getId(), "Launch Q1");
    }

    @Test
    void notificationFailureDoesNotRollBackMemberCreation() {
        UUID actor = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Project project = new Project(UUID.randomUUID(), actor, "Launch Q1", null, "#84CC16");
        when(projectRepository.findByIdAndOwnerId(project.getId(), actor)).thenReturn(Optional.of(project));
        when(memberRepository.findByProjectIdAndUserId(project.getId(), member)).thenReturn(Optional.empty());
        doThrow(new RuntimeException("notification-service unreachable"))
                .when(notificationClient).notifyMemberAdded(any(), any(), any(), anyString());

        ProjectMemberView saved = service.addMember(actor, project.getId(), member);

        assertThat(saved.userId()).isEqualTo(member);
        verify(memberRepository).save(any(ProjectMember.class));
    }
}
