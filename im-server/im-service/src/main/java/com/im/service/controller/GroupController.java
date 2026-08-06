package com.im.service.controller;

import com.im.common.dto.ApiResult;
import com.im.service.dto.*;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImGroupInviteLink;
import com.im.service.service.IGroupService;
import com.im.service.util.UserContext;
import com.im.service.vo.GroupMemberVO;
import com.im.service.vo.GroupPermissionVO;
import com.im.service.vo.InviteLinkInfoVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/group")
@RequiredArgsConstructor
public class GroupController {

    private final IGroupService groupService;
    private final UserContext userContext;

    @PostMapping
    public ApiResult<ImChatRoom> createGroup(@Valid @RequestBody CreateGroupDTO dto) {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(groupService.createGroup(userId, dto.getName(), dto.getMemberIds(), dto.getAvatar()));
    }

    @DeleteMapping("/{groupId}")
    public ApiResult<Void> dissolveGroup(@PathVariable Long groupId) {
        Long userId = userContext.getCurrentUserId();
        groupService.dissolveGroup(groupId, userId);
        return ApiResult.success();
    }

    @PostMapping("/{groupId}/member")
    public ApiResult<Void> addMember(@PathVariable Long groupId,
                                     @Valid @RequestBody AddGroupMemberDTO dto) {
        Long userId = userContext.getCurrentUserId();
        groupService.addMember(groupId, userId, dto.getUserId());
        return ApiResult.success();
    }

    @DeleteMapping("/{groupId}/member/{memberUserId}")
    public ApiResult<Void> removeMember(@PathVariable Long groupId,
                                        @PathVariable Long memberUserId) {
        Long userId = userContext.getCurrentUserId();
        groupService.removeMember(groupId, userId, memberUserId);
        return ApiResult.success();
    }

    @PostMapping("/{groupId}/leave")
    public ApiResult<Void> leaveGroup(@PathVariable Long groupId) {
        Long userId = userContext.getCurrentUserId();
        groupService.leaveGroup(groupId, userId);
        return ApiResult.success();
    }

    @PutMapping("/{groupId}/admin")
    public ApiResult<Void> setAdmin(@PathVariable Long groupId,
                                    @Valid @RequestBody SetGroupAdminDTO dto) {
        Long userId = userContext.getCurrentUserId();
        groupService.setAdmin(groupId, userId, dto.getUserId(), Boolean.TRUE.equals(dto.getIsAdmin()));
        return ApiResult.success();
    }

    @GetMapping("/{groupId}/members")
    public ApiResult<List<GroupMemberVO>> getGroupMembers(@PathVariable Long groupId) {
        return ApiResult.success(groupService.getGroupMembers(groupId));
    }

    @PutMapping("/{groupId}")
    public ApiResult<Void> updateGroupInfo(@PathVariable Long groupId,
                                           @Valid @RequestBody UpdateGroupInfoDTO dto) {
        Long userId = userContext.getCurrentUserId();
        groupService.updateGroupInfo(groupId, userId, dto.getName(), dto.getAvatar(), dto.getAnnouncement());
        return ApiResult.success();
    }

    @PostMapping("/{groupId}/transfer")
    public ApiResult<Void> transferOwner(@PathVariable Long groupId,
                                         @Valid @RequestBody TransferOwnerDTO dto) {
        Long userId = userContext.getCurrentUserId();
        groupService.transferOwner(groupId, userId, dto.getNewOwnerId());
        return ApiResult.success();
    }

    @PostMapping("/{groupId}/mute")
    public ApiResult<Void> muteMember(@PathVariable Long groupId,
                                      @Valid @RequestBody MuteMemberDTO dto) {
        Long userId = userContext.getCurrentUserId();
        groupService.muteMember(groupId, userId, dto.getUserId(), Boolean.TRUE.equals(dto.getMute()));
        return ApiResult.success();
    }

    @GetMapping("/{groupId}/permissions")
    public ApiResult<List<GroupPermissionVO>> getPermissions(@PathVariable Long groupId) {
        return ApiResult.success(groupService.getGroupPermissions(groupId));
    }

    @PutMapping("/{groupId}/permissions")
    public ApiResult<Void> updatePermission(@PathVariable Long groupId,
                                            @RequestBody GroupPermissionDTO dto) {
        Long userId = userContext.getCurrentUserId();
        groupService.updateGroupPermission(groupId, userId, dto);
        return ApiResult.success();
    }

    /** 创建邀请链接 */
    @PostMapping("/{groupId}/invite-link")
    public ApiResult<ImGroupInviteLink> createInviteLink(
            @PathVariable Long groupId,
            @RequestBody Map<String, Object> body) {
        Long userId = userContext.getCurrentUserId();
        String name = (String) body.get("name");
        String expireAtStr = (String) body.get("expireAt");
        LocalDateTime expireAt = expireAtStr != null ? LocalDateTime.parse(expireAtStr) : null;
        Integer maxUses = body.get("maxUses") != null ? ((Number) body.get("maxUses")).intValue() : null;
        return ApiResult.success(groupService.createInviteLink(groupId, userId, name, expireAt, maxUses));
    }

    /** 获取群所有邀请链接 */
    @GetMapping("/{groupId}/invite-links")
    public ApiResult<List<ImGroupInviteLink>> getInviteLinks(@PathVariable Long groupId) {
        return ApiResult.success(groupService.getInviteLinks(groupId));
    }

    /** 撤销邀请链接 */
    @DeleteMapping("/invite-link/{token}")
    public ApiResult<Void> revokeInviteLink(@PathVariable String token) {
        groupService.revokeInviteLink(token);
        return ApiResult.success();
    }

    /** 通过邀请链接加入群 */
    @PostMapping("/join/{token}")
    public ApiResult<ImChatRoom> joinByInviteLink(@PathVariable String token) {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(groupService.joinByInviteLink(token, userId));
    }

    /** 查询邀请链接详情（卡片渲染用） */
    @GetMapping("/invite-link/{token}/info")
    public ApiResult<InviteLinkInfoVO> getInviteLinkInfo(@PathVariable String token) {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(groupService.getInviteLinkInfo(token, userId));
    }
}
