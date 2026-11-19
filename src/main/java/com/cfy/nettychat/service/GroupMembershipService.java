package com.cfy.nettychat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cfy.nettychat.entity.GroupEntity;
import com.cfy.nettychat.entity.GroupMemberEntity;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.GroupMapper;
import com.cfy.nettychat.mapper.GroupMemberMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class GroupMembershipService {
    private final UserService userService;
    private final GroupMapper groupMapper;
    private final GroupMemberMapper groupMemberMapper;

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
    private String requireUsername(String username, String message) {
        if (!StringUtils.hasText(username)) throw new BusinessException(message);
        return username.trim();
    }

    private void ensureUserExists(String username) {
        if (userService.findByUsername(username) == null) throw new BusinessException("用户不存在");
    }

    private GroupEntity requireGroup(Long groupId) {
        if (groupId == null || groupId <= 0) throw new BusinessException("群ID不合法");
        GroupEntity group = groupMapper.selectById(groupId);
        if (group == null) throw new BusinessException("群聊不存在");
        return group;
    }

    private boolean matchesUsername(String a, String b) {
        return a != null && b != null && a.equalsIgnoreCase(b);
    }
}
