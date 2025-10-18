package com.cfy.nettychat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cfy.nettychat.dto.GroupInvitationNotification;
import com.cfy.nettychat.dto.GroupInvitationView;
import com.cfy.nettychat.dto.GroupJoinCandidateView;
import com.cfy.nettychat.dto.GroupJoinRequestView;
import com.cfy.nettychat.dto.GroupMemberView;
import com.cfy.nettychat.dto.GroupSummaryView;
import com.cfy.nettychat.entity.GroupEntity;
import com.cfy.nettychat.entity.GroupInvitationEntity;
import com.cfy.nettychat.entity.GroupJoinRequestEntity;
import com.cfy.nettychat.entity.GroupMemberEntity;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.GroupInvitationMapper;
import com.cfy.nettychat.mapper.GroupJoinRequestMapper;
import com.cfy.nettychat.mapper.GroupMapper;
import com.cfy.nettychat.mapper.GroupMemberMapper;
import com.cfy.nettychat.model.GroupJoinRequestStatus;
import com.cfy.nettychat.model.GroupInvitationStatus;
import com.cfy.nettychat.netty.NioWebSocketHolder;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 群聊邀请相关业务流程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupService {

    private static final String ROLE_OWNER = "owner";
    private static final String ROLE_MEMBER = "member";

    private final UserService userService;
    private final GroupMapper groupMapper;
    private final GroupMemberMapper groupMemberMapper;
    private final GroupInvitationMapper groupInvitationMapper;
    private final GroupJoinRequestMapper groupJoinRequestMapper;
    private final ObjectMapper objectMapper;

    /**
     * 向好友发送建群邀请。
     */
    @Transactional
    public GroupInvitationEntity inviteFriendToCreateGroup(String inviterUsername,
                                                           String targetUsername,
                                                           String groupName) {
        String inviter = requireUsername(inviterUsername, "发起人不能为空");
        String invitee = requireUsername(targetUsername, "受邀人不能为空");
        if (Objects.equals(inviter, invitee)) {
            throw new BusinessException("不能邀请自己建群");
        }
        String resolvedGroupName = requireGroupName(groupName);
        ensureGroupNameUnique(resolvedGroupName, null);

        ensureUserExists(inviter);
        ensureUserExists(invitee);
        ensureFriendship(inviter, invitee);

        GroupInvitationEntity existingPending = groupInvitationMapper.selectOne(
                Wrappers.<GroupInvitationEntity>lambdaQuery()
                        .eq(GroupInvitationEntity::getInviterUsername, inviter)
                        .eq(GroupInvitationEntity::getInviteeUsername, invitee)
                        .eq(GroupInvitationEntity::getStatus, GroupInvitationStatus.PENDING.name())
        );
        if (existingPending != null) {
            throw new BusinessException("存在待处理的建群邀请");
        }

        GroupInvitationEntity invitation = GroupInvitationEntity.builder()
                .inviterUsername(inviter)
                .inviteeUsername(invitee)
                .groupName(resolvedGroupName)
                .status(GroupInvitationStatus.PENDING.name())
                .build();
        groupInvitationMapper.insert(invitation);
        log.info("User {} invites {} to create group {}", inviter, invitee, resolvedGroupName);
        GroupInvitationEntity persisted = groupInvitationMapper.selectById(invitation.getId());
        GroupInvitationEntity effective = persisted != null ? persisted : invitation;
        notifyInvitationUpdate(inviter, "created", effective, null);
        notifyInvitationUpdate(invitee, "created", effective, null);
        return effective;
    }

    /**
     * 查询当前用户作为受邀人的待处理邀请列表。
     */
    public List<GroupInvitationEntity> listPendingInvitations(String inviteeUsername) {
        String invitee = requireUsername(inviteeUsername, "受邀人不能为空");
        ensureUserExists(invitee);
        return groupInvitationMapper.selectList(
                Wrappers.<GroupInvitationEntity>lambdaQuery()
                        .eq(GroupInvitationEntity::getInviteeUsername, invitee)
                        .eq(GroupInvitationEntity::getStatus, GroupInvitationStatus.PENDING.name())
                        .orderByDesc(GroupInvitationEntity::getCreatedAt)
        );
    }

    /**
     * 查询当前用户发出的待处理邀请。
     */
    public List<GroupInvitationEntity> listPendingOutgoingInvitations(String inviterUsername) {
        String inviter = requireUsername(inviterUsername, "发起人不能为空");
        ensureUserExists(inviter);
        return groupInvitationMapper.selectList(
                Wrappers.<GroupInvitationEntity>lambdaQuery()
                        .eq(GroupInvitationEntity::getInviterUsername, inviter)
                        .eq(GroupInvitationEntity::getStatus, GroupInvitationStatus.PENDING.name())
                        .orderByDesc(GroupInvitationEntity::getCreatedAt)
        );
    }

    /**
     * 接受邀请，创建群聊并将双方加入群组。
     */
    @Transactional
    public GroupSummaryView acceptInvitation(String inviteeUsername, Long invitationId) {
        String invitee = requireUsername(inviteeUsername, "受邀人不能为空");
        if (invitationId == null || invitationId <= 0) {
            throw new BusinessException("邀请ID不合法");
        }
        GroupInvitationEntity invitation = groupInvitationMapper.selectById(invitationId);
        if (invitation == null) {
            throw new BusinessException("邀请不存在");
        }
        if (!matchesUsername(invitee, invitation.getInviteeUsername())) {
            log.warn("User {} attempted to handle invitation {} owned by {}", invitee, invitationId, invitation.getInviteeUsername());
            throw new BusinessException("无权处理该邀请");
        }
        GroupInvitationStatus status = GroupInvitationStatus.fromString(invitation.getStatus());
        if (status != GroupInvitationStatus.PENDING) {
            throw new BusinessException("邀请已被处理");
        }
        ensureUserExists(invitation.getInviterUsername());
        ensureUserExists(invitee);
        ensureFriendship(invitation.getInviterUsername(), invitee);

        ensureGroupNameUnique(invitation.getGroupName(), null);

        GroupEntity group = GroupEntity.builder()
                .groupName(invitation.getGroupName())
                .ownerUsername(invitation.getInviterUsername())
                .build();
        groupMapper.insert(group);

        addMember(group.getId(), invitation.getInviterUsername(), ROLE_OWNER);
        addMember(group.getId(), invitee, ROLE_MEMBER);

        invitation.setStatus(GroupInvitationStatus.ACCEPTED.name());
        invitation.setRespondedAt(LocalDateTime.now());
        invitation.setResultGroupId(group.getId());
        groupInvitationMapper.updateById(invitation);
        log.info("User {} accepted group invitation {} and group {} created", invitee, invitationId, group.getId());
        GroupSummaryView summary = buildGroupSummary(group.getId());
        notifyInvitationUpdate(invitation.getInviterUsername(), "accepted", invitation, summary);
        notifyInvitationUpdate(invitee, "accepted", invitation, summary);
        return summary;
    }

    /**
     * 拒绝邀请。
     */
    @Transactional
    public void rejectInvitation(String inviteeUsername, Long invitationId) {
        String invitee = requireUsername(inviteeUsername, "受邀人不能为空");
        if (invitationId == null || invitationId <= 0) {
            throw new BusinessException("邀请ID不合法");
        }
        GroupInvitationEntity invitation = groupInvitationMapper.selectById(invitationId);
        if (invitation == null) {
            throw new BusinessException("邀请不存在");
        }
        if (!matchesUsername(invitee, invitation.getInviteeUsername())) {
            log.warn("User {} attempted to handle invitation {} owned by {}", invitee, invitationId, invitation.getInviteeUsername());
            throw new BusinessException("无权处理该邀请");
        }
        GroupInvitationStatus status = GroupInvitationStatus.fromString(invitation.getStatus());
        if (status != GroupInvitationStatus.PENDING) {
            throw new BusinessException("邀请已被处理");
        }

        invitation.setStatus(GroupInvitationStatus.REJECTED.name());
        invitation.setRespondedAt(LocalDateTime.now());
        groupInvitationMapper.updateById(invitation);
        log.info("User {} rejected group invitation {}", invitee, invitationId);
        notifyInvitationUpdate(invitation.getInviterUsername(), "rejected", invitation, null);
        notifyInvitationUpdate(invitee, "rejected", invitation, null);
    }

    /**
     * 发送加群申请。
     */
    @Transactional
    public GroupJoinRequestEntity requestJoinGroup(String requesterUsername, Long groupId) {
        String requester = requireUsername(requesterUsername, "申请人不能为空");
        Long resolvedGroupId = requireGroupId(groupId);
        ensureUserExists(requester);
        GroupEntity group = requireGroup(resolvedGroupId);
        if (matchesUsername(group.getOwnerUsername(), requester)) {
            throw new BusinessException("群主无需申请即可管理群聊");
        }
        if (isMemberOfGroup(requester, resolvedGroupId)) {
            throw new BusinessException("已是该群成员");
        }
        GroupJoinRequestEntity existing = groupJoinRequestMapper.selectOne(
                Wrappers.<GroupJoinRequestEntity>lambdaQuery()
                        .eq(GroupJoinRequestEntity::getGroupId, resolvedGroupId)
                        .eq(GroupJoinRequestEntity::getRequesterUsername, requester)
        );
        LocalDateTime now = LocalDateTime.now();
        if (existing != null) {
            GroupJoinRequestStatus status = GroupJoinRequestStatus.fromNullableString(existing.getStatus());
            if (status == GroupJoinRequestStatus.PENDING) {
                throw new BusinessException("已提交申请，请等待群主处理");
            }
            if (status == GroupJoinRequestStatus.APPROVED) {
                throw new BusinessException("申请已通过，请直接进入群聊");
            }
            existing.setStatus(GroupJoinRequestStatus.PENDING.name());
            existing.setCreatedAt(now);
            existing.setRespondedAt(null);
            existing.setRespondedBy(null);
            groupJoinRequestMapper.updateById(existing);
            log.info("User {} renewed join request {} for group {}", requester, existing.getId(), resolvedGroupId);
            return existing;
        }
        GroupJoinRequestEntity entity = GroupJoinRequestEntity.builder()
                .groupId(resolvedGroupId)
                .requesterUsername(requester)
                .status(GroupJoinRequestStatus.PENDING.name())
                .createdAt(now)
                .build();
        groupJoinRequestMapper.insert(entity);
        log.info("User {} requested to join group {}", requester, resolvedGroupId);
        return groupJoinRequestMapper.selectById(entity.getId());
    }

    /**
     * 群主查看名下群聊的待处理加群申请。
     */
    public List<GroupJoinRequestEntity> listPendingJoinRequestsForOwner(String ownerUsername) {
        String owner = requireUsername(ownerUsername, "群主不能为空");
        ensureUserExists(owner);
        List<GroupEntity> ownedGroups = groupMapper.selectList(
                Wrappers.<GroupEntity>lambdaQuery()
                        .eq(GroupEntity::getOwnerUsername, owner)
        );
        if (ownedGroups.isEmpty()) {
            return List.of();
        }
        Set<Long> groupIds = ownedGroups.stream()
                .map(GroupEntity::getId)
                .collect(Collectors.toSet());
        if (groupIds.isEmpty()) {
            return List.of();
        }
        return groupJoinRequestMapper.selectList(
                Wrappers.<GroupJoinRequestEntity>lambdaQuery()
                        .in(GroupJoinRequestEntity::getGroupId, groupIds)
                        .eq(GroupJoinRequestEntity::getStatus, GroupJoinRequestStatus.PENDING.name())
                        .orderByDesc(GroupJoinRequestEntity::getCreatedAt)
        );
    }

    /**
     * 查询当前用户发出的加群申请。
     */
    public List<GroupJoinRequestEntity> listJoinRequestsByRequester(String requesterUsername) {
        String requester = requireUsername(requesterUsername, "用户名不能为空");
        ensureUserExists(requester);
        return groupJoinRequestMapper.selectList(
                Wrappers.<GroupJoinRequestEntity>lambdaQuery()
                        .eq(GroupJoinRequestEntity::getRequesterUsername, requester)
                        .orderByDesc(GroupJoinRequestEntity::getCreatedAt)
        );
    }

    /**
     * 群主审批通过加群申请。
     */
    @Transactional
    public GroupJoinRequestEntity approveJoinRequest(String ownerUsername, Long requestId) {
        String owner = requireUsername(ownerUsername, "操作用户不能为空");
        ensureUserExists(owner);
        GroupJoinRequestEntity request = requireJoinRequest(requestId);
        GroupEntity group = requireGroup(request.getGroupId());
        if (!matchesUsername(group.getOwnerUsername(), owner)) {
            throw new BusinessException("仅群主可以审批该请求");
        }
        GroupJoinRequestStatus status = GroupJoinRequestStatus.fromNullableString(request.getStatus());
        if (status != GroupJoinRequestStatus.PENDING) {
            throw new BusinessException("加群申请已处理");
        }
        if (!isMemberOfGroup(request.getRequesterUsername(), group.getId())) {
            addMember(group.getId(), request.getRequesterUsername(), ROLE_MEMBER);
        }
        request.setStatus(GroupJoinRequestStatus.APPROVED.name());
        request.setRespondedAt(LocalDateTime.now());
        request.setRespondedBy(owner);
        groupJoinRequestMapper.updateById(request);
        log.info("Owner {} approved join request {} for group {}", owner, requestId, group.getId());
        return request;
    }

    /**
     * 群主拒绝加群申请。
     */
    @Transactional
    public GroupJoinRequestEntity rejectJoinRequest(String ownerUsername, Long requestId) {
        String owner = requireUsername(ownerUsername, "操作用户不能为空");
        ensureUserExists(owner);
        GroupJoinRequestEntity request = requireJoinRequest(requestId);
        GroupEntity group = requireGroup(request.getGroupId());
        if (!matchesUsername(group.getOwnerUsername(), owner)) {
            throw new BusinessException("仅群主可以审批该请求");
        }
        GroupJoinRequestStatus status = GroupJoinRequestStatus.fromNullableString(request.getStatus());
        if (status != GroupJoinRequestStatus.PENDING) {
            throw new BusinessException("加群申请已处理");
        }
        request.setStatus(GroupJoinRequestStatus.REJECTED.name());
        request.setRespondedAt(LocalDateTime.now());
        request.setRespondedBy(owner);
        groupJoinRequestMapper.updateById(request);
        log.info("Owner {} rejected join request {} for group {}", owner, requestId, group.getId());
        return request;
    }

    /**
     * 搜索当前用户可申请加入的群聊。
     */
    public List<GroupJoinCandidateView> searchJoinCandidates(String username, String keyword, int limit) {
        String normalized = requireUsername(username, "用户名不能为空");
        ensureUserExists(normalized);
        if (!StringUtils.hasText(keyword)) {
            return List.of();
        }
        String pattern = keyword.trim();
        int pageSize = Math.min(Math.max(limit, 1), 50);
        List<GroupEntity> candidates = groupMapper.selectList(
                Wrappers.<GroupEntity>lambdaQuery()
                        .like(GroupEntity::getGroupName, pattern)
                        .orderByDesc(GroupEntity::getCreatedAt)
                        .last("LIMIT " + pageSize)
        );
        if (candidates.isEmpty()) {
            return List.of();
        }
        Set<Long> joinedGroupIds = groupMemberMapper.selectList(
                        Wrappers.<GroupMemberEntity>lambdaQuery()
                                .eq(GroupMemberEntity::getMemberUsername, normalized)
                ).stream()
                .map(GroupMemberEntity::getGroupId)
                .collect(Collectors.toSet());
        List<GroupJoinRequestEntity> requests = groupJoinRequestMapper.selectList(
                Wrappers.<GroupJoinRequestEntity>lambdaQuery()
                        .eq(GroupJoinRequestEntity::getRequesterUsername, normalized)
        );
        Set<Long> pendingGroupIds = requests.stream()
                .filter(entity -> GroupJoinRequestStatus.fromNullableString(entity.getStatus()) == GroupJoinRequestStatus.PENDING)
                .map(GroupJoinRequestEntity::getGroupId)
                .collect(Collectors.toSet());
        return candidates.stream()
                .map(group -> GroupJoinCandidateView.builder()
                        .id(group.getId())
                        .groupName(group.getGroupName())
                        .ownerUsername(group.getOwnerUsername())
                        .createdAt(group.getCreatedAt())
                        .member(joinedGroupIds.contains(group.getId()))
                        .pending(pendingGroupIds.contains(group.getId()))
                        .build())
                .filter(candidate -> !candidate.isMember())
                .collect(Collectors.toList());
    }

    /**
     * 查询用户所在的群聊列表。
     */
    public List<GroupSummaryView> listGroupSummaries(String username) {
        String normalized = requireUsername(username, "用户名不能为空");
        ensureUserExists(normalized);
        List<GroupMemberEntity> memberships = groupMemberMapper.selectList(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getMemberUsername, normalized)
        );
        if (memberships.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> groupIds = memberships.stream()
                .map(GroupMemberEntity::getGroupId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<GroupEntity> groups = groupMapper.selectBatchIds(groupIds);
        if (groups.isEmpty()) {
            return List.of();
        }
        Map<Long, GroupEntity> groupMap = groups.stream()
                .collect(Collectors.toMap(GroupEntity::getId, g -> g));
        List<GroupMemberEntity> relatedMembers = groupMemberMapper.selectList(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .in(GroupMemberEntity::getGroupId, groupIds)
        );
        Map<Long, Long> memberCounts = relatedMembers.stream()
                .collect(Collectors.groupingBy(GroupMemberEntity::getGroupId, Collectors.counting()));
        return groupIds.stream()
                .map(groupMap::get)
                .filter(Objects::nonNull)
                .map(group -> toGroupSummaryView(group, memberCounts.getOrDefault(group.getId(), 0L)))
                .collect(Collectors.toList());
    }

    /**
     * 查询指定群聊成员列表，只有群成员可以查看。
     */
    public List<GroupMemberView> listGroupMembers(String username, Long groupId) {
        String normalized = requireUsername(username, "用户名不能为空");
        ensureUserExists(normalized);
        Long resolvedGroupId = requireGroupId(groupId);
        if (!isMemberOfGroup(normalized, resolvedGroupId)) {
            throw new BusinessException("仅群成员可以查看成员列表");
        }
        List<GroupMemberEntity> members = groupMemberMapper.selectList(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, resolvedGroupId)
                        .orderByAsc(GroupMemberEntity::getId)
        );
        return members.stream()
                .map(this::toMemberView)
                .collect(Collectors.toList());
    }

    /**
     * 生成指定群聊的摘要信息。
     */
    public GroupSummaryView buildGroupSummary(Long groupId) {
        Long resolvedGroupId = requireGroupId(groupId);
        GroupEntity group = groupMapper.selectById(resolvedGroupId);
        if (group == null) {
            throw new BusinessException("群聊不存在");
        }
        long memberCount = groupMemberMapper.selectCount(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, resolvedGroupId)
        );
        return toGroupSummaryView(group, memberCount);
    }

    /**
     * 将邀请实体转换为视图对象。
     */
    public GroupInvitationView toInvitationView(GroupInvitationEntity entity) {
        if (entity == null) {
            return null;
        }
        return GroupInvitationView.builder()
                .id(entity.getId())
                .inviterUsername(entity.getInviterUsername())
                .inviteeUsername(entity.getInviteeUsername())
                .groupName(entity.getGroupName())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .respondedAt(entity.getRespondedAt())
                .resultGroupId(entity.getResultGroupId())
                .build();
    }

    /**
     * 将加群申请实体转换为视图对象。
     */
    public GroupJoinRequestView toJoinRequestView(GroupJoinRequestEntity entity) {
        if (entity == null) {
            return null;
        }
        GroupEntity group = groupMapper.selectById(entity.getGroupId());
        return toJoinRequestView(entity, group);
    }

    public GroupJoinRequestView toJoinRequestView(GroupJoinRequestEntity entity, GroupEntity group) {
        if (entity == null) {
            return null;
        }
        return GroupJoinRequestView.builder()
                .id(entity.getId())
                .groupId(entity.getGroupId())
                .groupName(group != null ? group.getGroupName() : null)
                .ownerUsername(group != null ? group.getOwnerUsername() : null)
                .requesterUsername(entity.getRequesterUsername())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .respondedAt(entity.getRespondedAt())
                .respondedBy(entity.getRespondedBy())
                .build();
    }

    private void addMember(Long groupId, String username, String role) {
        GroupMemberEntity member = GroupMemberEntity.builder()
                .groupId(groupId)
                .memberUsername(username)
                .role(role)
                .build();
        groupMemberMapper.insert(member);
    }

    private GroupJoinRequestEntity requireJoinRequest(Long requestId) {
        if (requestId == null || requestId <= 0) {
            throw new BusinessException("申请ID不合法");
        }
        GroupJoinRequestEntity entity = groupJoinRequestMapper.selectById(requestId);
        if (entity == null) {
            throw new BusinessException("加群申请不存在");
        }
        return entity;
    }

    private GroupEntity requireGroup(Long groupId) {
        Long resolvedGroupId = requireGroupId(groupId);
        GroupEntity group = groupMapper.selectById(resolvedGroupId);
        if (group == null) {
            throw new BusinessException("群聊不存在");
        }
        return group;
    }

    private String requireUsername(String username, String message) {
        if (!StringUtils.hasText(username)) {
            throw new BusinessException(message);
        }
        return username.trim();
    }

    private String requireGroupName(String groupName) {
        if (!StringUtils.hasText(groupName)) {
            throw new BusinessException("群名称不能为空");
        }
        String normalized = groupName.trim();
        if (normalized.length() < 2) {
            throw new BusinessException("群名称至少包含两个字符");
        }
        if (normalized.length() > 50) {
            throw new BusinessException("群名称过长");
        }
        return normalized;
    }

    private Long requireGroupId(Long groupId) {
        if (groupId == null || groupId <= 0) {
            throw new BusinessException("群ID不合法");
        }
        return groupId;
    }

    private void ensureUserExists(String username) {
        if (userService.findByUsername(username) == null) {
            throw new BusinessException("用户不存在");
        }
    }

    private void ensureGroupNameUnique(String groupName, Long excludeGroupId) {
        Long count = groupMapper.selectCount(
                Wrappers.<GroupEntity>lambdaQuery()
                        .eq(GroupEntity::getGroupName, groupName)
                        .ne(excludeGroupId != null, GroupEntity::getId, excludeGroupId)
        );
        if (count != null && count > 0) {
            throw new BusinessException("群名称已存在");
        }
    }

    private void ensureFriendship(String inviter, String invitee) {
        if (!userService.areFriends(inviter, invitee)) {
            throw new BusinessException("仅限邀请好友建群");
        }
    }

    private boolean isMemberOfGroup(String username, Long groupId) {
        return groupMemberMapper.selectCount(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, groupId)
                        .eq(GroupMemberEntity::getMemberUsername, username)
        ) > 0;
    }

    private boolean matchesUsername(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return a.equalsIgnoreCase(b);
    }

    private GroupSummaryView toGroupSummaryView(GroupEntity entity, long memberCount) {
        return GroupSummaryView.builder()
                .id(entity.getId())
                .groupName(entity.getGroupName())
                .ownerUsername(entity.getOwnerUsername())
                .createdAt(entity.getCreatedAt())
                .memberCount(memberCount)
                .build();
    }

    private GroupMemberView toMemberView(GroupMemberEntity entity) {
        return GroupMemberView.builder()
                .username(entity.getMemberUsername())
                .role(entity.getRole())
                .joinedAt(entity.getJoinedAt())
                .build();
    }

    private void notifyInvitationUpdate(String username,
                                        String action,
                                        GroupInvitationEntity invitation,
                                        GroupSummaryView groupSummary) {
        Channel channel = NioWebSocketHolder.getChannel(username);
        if (channel == null) {
            return;
        }
        GroupInvitationNotification notification = GroupInvitationNotification.builder()
                .action(action)
                .invitation(toInvitationView(invitation))
                .group(groupSummary)
                .build();
        try {
            String payload = objectMapper.writeValueAsString(notification);
            channel.writeAndFlush(new TextWebSocketFrame(payload));
        } catch (JsonProcessingException ex) {
            log.warn("Failed to push group invitation notification to {}: {}", username, ex.getMessage());
        }
    }

    @Transactional
    public void disbandGroup(String operatorUsername, Long groupId) {
        String operator = requireUsername(operatorUsername, "操作用户不能为空");
        ensureUserExists(operator);
        GroupEntity group = requireGroup(groupId);
        if (!matchesUsername(group.getOwnerUsername(), operator)) {
            throw new BusinessException("仅群主可以解散群聊");
        }
        int removed = groupMemberMapper.delete(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, group.getId())
        );
        groupMapper.deleteById(group.getId());
        log.info("Group {} disbanded by {} (removed {} members)", group.getId(), operator, removed);
    }

    @Transactional
    public boolean exitGroup(String username, Long groupId) {
        String normalized = requireUsername(username, "用户名不能为空");
        ensureUserExists(normalized);
        GroupEntity group = requireGroup(groupId);
        GroupMemberEntity membership = groupMemberMapper.selectOne(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, group.getId())
                        .eq(GroupMemberEntity::getMemberUsername, normalized)
        );
        if (membership == null) {
            throw new BusinessException("当前用户不在该群聊中");
        }
        if (matchesUsername(group.getOwnerUsername(), normalized)) {
            disbandGroup(normalized, groupId);
            return true;
        }
        groupMemberMapper.delete(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, group.getId())
                        .eq(GroupMemberEntity::getMemberUsername, normalized)
        );
        log.info("User {} exited group {}", normalized, groupId);
        return false;
    }

    public Long getOwnerId(Long groupId) {
        GroupEntity group = requireGroup(groupId);
        UserEntity owner = userService.findByUsername(group.getOwnerUsername());
        return owner != null ? owner.getId() : null;
    }
}
