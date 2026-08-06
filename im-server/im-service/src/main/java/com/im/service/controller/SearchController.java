package com.im.service.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.im.common.dto.ApiResult;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImChatRoomMember;
import com.im.service.entity.ImFriend;
import com.im.service.entity.ImMessage;
import com.im.service.entity.ImUser;
import com.im.service.mapper.ImChatRoomMapper;
import com.im.service.mapper.ImChatRoomMemberMapper;
import com.im.service.mapper.ImFriendMapper;
import com.im.service.mapper.ImMessageMapper;
import com.im.service.mapper.ImUserMapper;
import com.im.service.util.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final ImUserMapper userMapper;
    private final ImChatRoomMapper chatRoomMapper;
    private final ImChatRoomMemberMapper memberMapper;
    private final ImFriendMapper friendMapper;
    private final ImMessageMapper messageMapper;
    private final UserContext userContext;

    /** 全局搜索：聚合返回联系人、群聊、消息 */
    @GetMapping("/global")
    public ApiResult<Map<String, Object>> globalSearch(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "5") int limit) {
        Long userId = userContext.getCurrentUserId();

        // 搜索好友（按昵称/用户名匹配）
        List<ImFriend> friendRecords = friendMapper.selectList(
                new LambdaQueryWrapper<ImFriend>()
                        .eq(ImFriend::getUserId, userId));
        List<Long> friendIds = friendRecords.stream().map(ImFriend::getFriendId).toList();

        List<ImUser> contacts = List.of();
        if (!friendIds.isEmpty()) {
            contacts = userMapper.selectList(
                    new LambdaQueryWrapper<ImUser>()
                            .in(ImUser::getId, friendIds)
                            .and(w -> w.like(ImUser::getNickname, keyword)
                                    .or().like(ImUser::getUsername, keyword))
                            .last("LIMIT " + limit));
        }

        // 搜索群聊（按群名匹配，仅搜自己加入的群）
        List<ImChatRoomMember> memberships = memberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getUserId, userId));
        List<Long> roomIds = memberships.stream().map(ImChatRoomMember::getRoomId).toList();

        List<ImChatRoom> groups = List.of();
        if (!roomIds.isEmpty()) {
            groups = chatRoomMapper.selectList(
                    new LambdaQueryWrapper<ImChatRoom>()
                            .in(ImChatRoom::getId, roomIds)
                            .eq(ImChatRoom::getRoomType, 1)
                            .eq(ImChatRoom::getStatus, 1)
                            .like(ImChatRoom::getName, keyword)
                            .last("LIMIT " + limit));
        }

        // 搜索消息（按内容匹配，仅搜自己参与的消息）
        List<ImMessage> messages = messageMapper.selectList(
                new LambdaQueryWrapper<ImMessage>()
                        .like(ImMessage::getContent, keyword)
                        .eq(ImMessage::getMsgType, 0)
                        .ne(ImMessage::getStatus, 3)
                        .in(ImMessage::getReceiverId, roomIds)
                        .orderByDesc(ImMessage::getCreatedAt)
                        .last("LIMIT " + limit));

        Map<String, Object> result = new HashMap<>();
        result.put("contacts", contacts);
        result.put("groups", groups);
        result.put("messages", messages);
        return ApiResult.success(result);
    }
}
