package com.cfy.nettychat.controller;

import com.cfy.nettychat.dto.ApiResponse;
import com.cfy.nettychat.dto.GroupInvitationView;
import com.cfy.nettychat.dto.GroupInviteCommand;
import com.cfy.nettychat.dto.GroupJoinCandidateView;
import com.cfy.nettychat.dto.GroupJoinDecisionCommand;
import com.cfy.nettychat.dto.GroupJoinRequestCommand;
import com.cfy.nettychat.dto.GroupJoinRequestView;
import com.cfy.nettychat.dto.GroupMemberView;
import com.cfy.nettychat.dto.GroupSummaryView;
import com.cfy.nettychat.entity.GroupInvitationEntity;
import com.cfy.nettychat.entity.GroupJoinRequestEntity;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.service.GroupService;
import com.cfy.nettychat.service.UserService;
import com.cfy.nettychat.web.AuthTokenCookies;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for group creation, membership management, and join requests.
 */
@Slf4j
@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
public class GroupController {

    private final UserService userService;
    private final GroupService groupService;

    @PostMapping("/invite")
    public ApiResponse<GroupInvitationView> invite(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                   @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                   @RequestBody GroupInviteCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity inviter = userService.requireUserByToken(token);
        log.info("User {} sending group creation invite to {}", inviter.getUsername(), command.getTargetUsername());
        GroupInvitationEntity invitation = groupService.inviteFriendToCreateGroup(
                inviter.getUsername(),
                command.getTargetUsername(),
                command.getGroupName()
        );
        return ApiResponse.success("Group invitation sent", groupService.toInvitationView(invitation));
    }

    @GetMapping("/invitations/pending")
    public ApiResponse<List<GroupInvitationView>> listPending(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                              @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity invitee = userService.requireUserByToken(token);
        List<GroupInvitationView> views = groupService.listPendingInvitations(invitee.getUsername())
                .stream()
                .map(groupService::toInvitationView)
                .toList();
        return ApiResponse.success(views);
    }

    @GetMapping("/invitations/outgoing")
    public ApiResponse<List<GroupInvitationView>> listOutgoing(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                               @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity inviter = userService.requireUserByToken(token);
        List<GroupInvitationView> views = groupService.listPendingOutgoingInvitations(inviter.getUsername())
                .stream()
                .map(groupService::toInvitationView)
                .toList();
        return ApiResponse.success(views);
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public ApiResponse<GroupSummaryView> accept(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                @PathVariable Long invitationId) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity invitee = userService.requireUserByToken(token);
        GroupSummaryView summary = groupService.acceptInvitation(invitee.getUsername(), invitationId);
        return ApiResponse.success("Joined group", summary);
    }

    @PostMapping("/invitations/{invitationId}/reject")
    public ApiResponse<Void> reject(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                    @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                    @PathVariable Long invitationId) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity invitee = userService.requireUserByToken(token);
        groupService.rejectInvitation(invitee.getUsername(), invitationId);
        return ApiResponse.successMessage("Invitation rejected");
    }

    @GetMapping("/list")
    public ApiResponse<List<GroupSummaryView>> listGroups(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                          @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        List<GroupSummaryView> groups = groupService.listGroupSummaries(user.getUsername());
        return ApiResponse.success(groups);
    }

    @GetMapping("/{groupId}/members")
    public ApiResponse<List<GroupMemberView>> listMembers(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                          @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                          @PathVariable Long groupId) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        List<GroupMemberView> members = groupService.listGroupMembers(user.getUsername(), groupId);
        return ApiResponse.success(members);
    }

    @DeleteMapping("/{groupId}")
    public ApiResponse<Void> deleteGroup(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                         @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                         @PathVariable Long groupId) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        groupService.disbandGroup(user.getUsername(), groupId);
        return ApiResponse.successMessage("Group disbanded");
    }

    @PostMapping("/{groupId}/exit")
    public ApiResponse<Void> exitGroup(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                       @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                       @PathVariable Long groupId) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        boolean disbanded = groupService.exitGroup(user.getUsername(), groupId);
        return disbanded
                ? ApiResponse.successMessage("Group disbanded")
                : ApiResponse.successMessage("Left group");
    }

    @PostMapping("/join/requests")
    public ApiResponse<GroupJoinRequestView> requestJoin(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                         @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                         @RequestBody GroupJoinRequestCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity requester = userService.requireUserByToken(token);
        GroupJoinRequestEntity entity = groupService.requestJoinGroup(requester.getUsername(), command.getGroupId());
        return ApiResponse.success("Join request submitted", groupService.toJoinRequestView(entity));
    }

    @GetMapping("/join/requests/incoming")
    public ApiResponse<List<GroupJoinRequestView>> listIncomingJoinRequests(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                                            @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity owner = userService.requireUserByToken(token);
        List<GroupJoinRequestView> views = groupService.listPendingJoinRequestsForOwner(owner.getUsername())
                .stream()
                .map(groupService::toJoinRequestView)
                .toList();
        return ApiResponse.success(views);
    }

    @GetMapping("/join/requests/outgoing")
    public ApiResponse<List<GroupJoinRequestView>> listOutgoingJoinRequests(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                                            @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity requester = userService.requireUserByToken(token);
        List<GroupJoinRequestView> views = groupService.listJoinRequestsByRequester(requester.getUsername())
                .stream()
                .map(groupService::toJoinRequestView)
                .toList();
        return ApiResponse.success(views);
    }

    @PostMapping("/join/requests/{requestId}/decision")
    public ApiResponse<GroupJoinRequestView> decideJoinRequest(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                               @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                               @PathVariable Long requestId,
                                                               @RequestBody GroupJoinDecisionCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity owner = userService.requireUserByToken(token);
        GroupJoinRequestEntity entity = command.isApprove()
                ? groupService.approveJoinRequest(owner.getUsername(), requestId)
                : groupService.rejectJoinRequest(owner.getUsername(), requestId);
        String message = command.isApprove() ? "Join request approved" : "Join request rejected";
        return ApiResponse.success(message, groupService.toJoinRequestView(entity));
    }

    @GetMapping("/search")
    public ApiResponse<List<GroupJoinCandidateView>> searchGroups(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                                  @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                                  @RequestParam("keyword") String keyword,
                                                                  @RequestParam(value = "limit", defaultValue = "20") int limit) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        List<GroupJoinCandidateView> results = groupService.searchJoinCandidates(user.getUsername(), keyword, limit);
        return ApiResponse.success(results);
    }
}
