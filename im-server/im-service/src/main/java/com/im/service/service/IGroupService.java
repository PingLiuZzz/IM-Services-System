package com.im.service.service;

import com.im.service.dto.GroupPermissionDTO;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImGroupInviteLink;
import com.im.service.vo.GroupMemberVO;
import com.im.service.vo.GroupPermissionVO;
import com.im.service.vo.InviteLinkInfoVO;

import java.time.LocalDateTime;
import java.util.List;

public interface IGroupService {

    ImChatRoom createGroup(Long creatorId, String name, List<Long> memberIds, String avatar);

    void dissolveGroup(Long roomId, Long operatorId);

    void addMember(Long roomId, Long operatorId, Long newUserId);

    void removeMember(Long roomId, Long operatorId, Long targetUserId);

    void leaveGroup(Long roomId, Long userId);

    void setAdmin(Long roomId, Long operatorId, Long targetUserId, boolean isAdmin);

    List<GroupMemberVO> getGroupMembers(Long roomId);

    void updateGroupInfo(Long roomId, Long operatorId, String name, String avatar, String announcement);

    void transferOwner(Long roomId, Long currentOwnerId, Long newOwnerId);

    void muteMember(Long roomId, Long operatorId, Long targetUserId, boolean mute);

    List<GroupPermissionVO> getGroupPermissions(Long roomId);

    void updateGroupPermission(Long roomId, Long operatorId, GroupPermissionDTO dto);

    /** 创建邀请链接 */
    ImGroupInviteLink createInviteLink(Long roomId, Long creatorId, String name, LocalDateTime expireAt, Integer maxUses);

    /** 获取群所有邀请链接 */
    List<ImGroupInviteLink> getInviteLinks(Long roomId);

    /** 撤销邀请链接 */
    void revokeInviteLink(String token);

    /** 通过邀请链接加入群 */
    ImChatRoom joinByInviteLink(String token, Long userId);

    /** 查询邀请链接详情 */
    InviteLinkInfoVO getInviteLinkInfo(String token, Long userId);
}
