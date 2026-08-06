package com.im.service.controller;

import com.im.common.dto.ApiResult;
import com.im.service.dto.CreatePrivateRoomDTO;
import com.im.service.entity.ImChatRoom;
import com.im.service.service.IChatRoomService;
import com.im.service.util.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chatroom")
@RequiredArgsConstructor
public class ChatRoomController {

    private final IChatRoomService chatRoomService;
    private final UserContext userContext;

    @GetMapping("/public")
    public ApiResult<List<ImChatRoom>> listPublicRooms() {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(chatRoomService.listPublicRooms(userId));
    }

    @GetMapping("/user/{userId}")
    public ApiResult<List<ImChatRoom>> listUserRooms(@PathVariable Long userId) {
        return ApiResult.success(chatRoomService.listUserRooms(userId));
    }

    @PostMapping("/{roomId}/join")
    public ApiResult<Void> joinRoom(@PathVariable Long roomId,
                                    @RequestParam Long userId) {
        chatRoomService.joinRoom(roomId, userId);
        return ApiResult.success();
    }

    @PostMapping("/private")
    public ApiResult<ImChatRoom> getOrCreatePrivateRoom(@Valid @RequestBody CreatePrivateRoomDTO dto) {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(chatRoomService.getOrCreatePrivateRoom(userId, dto.getFriendId()));
    }

    @PostMapping("/{roomId}/leave")
    public ApiResult<Void> leaveRoom(@PathVariable Long roomId) {
        Long userId = userContext.getCurrentUserId();
        chatRoomService.leaveRoom(roomId, userId);
        return ApiResult.success();
    }

    /** 标记房间已读：更新用户在该房间的最后已读消息位置 */
    @PostMapping("/{roomId}/read")
    public ApiResult<Void> markAsRead(@PathVariable Long roomId, @RequestBody java.util.Map<String, Object> body) {
        Long userId = userContext.getCurrentUserId();
        Object raw = body.get("lastReadMsgId");
        Long lastReadMsgId = (raw instanceof Number n) ? n.longValue() : Long.parseLong(String.valueOf(raw));
        chatRoomService.markAsRead(roomId, userId, lastReadMsgId);
        return ApiResult.success();
    }

    /** 归档会话（隐藏但不退出） */
    @PostMapping("/{roomId}/hide")
    public ApiResult<Void> hideRoom(@PathVariable Long roomId) {
        Long userId = userContext.getCurrentUserId();
        chatRoomService.hideRoom(roomId, userId);
        return ApiResult.success();
    }

    /** 取消归档（恢复显示） */
    @PostMapping("/{roomId}/unhide")
    public ApiResult<Void> unhideRoom(@PathVariable Long roomId) {
        Long userId = userContext.getCurrentUserId();
        chatRoomService.unhideRoom(roomId, userId);
        return ApiResult.success();
    }

    /** 获取已归档的房间列表 */
    @GetMapping("/archived")
    public ApiResult<List<ImChatRoom>> listArchivedRooms() {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(chatRoomService.listHiddenRooms(userId));
    }
}
