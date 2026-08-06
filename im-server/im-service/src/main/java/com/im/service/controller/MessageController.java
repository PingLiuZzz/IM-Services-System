package com.im.service.controller;

import com.im.common.dto.ApiResult;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImMessage;
import com.im.service.service.IChatRoomService;
import com.im.service.service.IMessageService;
import com.im.service.util.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/message")
@RequiredArgsConstructor
public class MessageController {

    private final IMessageService messageService;
    private final IChatRoomService chatRoomService;
    private final UserContext userContext;

    @GetMapping("/history/{roomId}")
    public ApiResult<List<ImMessage>> getHistory(
            @PathVariable Long roomId,
            @RequestParam(required = false) Long lastMsgId,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResult.success(messageService.getHistoryMessages(roomId, lastMsgId, limit));
    }

    @GetMapping("/private/history")
    public ApiResult<List<ImMessage>> getPrivateHistory(
            @RequestParam Long friendId,
            @RequestParam(required = false) Long lastMsgId,
            @RequestParam(defaultValue = "50") int limit) {
        Long userId = userContext.getCurrentUserId();
        ImChatRoom room = chatRoomService.getOrCreatePrivateRoom(userId, friendId);
        return ApiResult.success(messageService.getPrivateHistory(room.getId(), lastMsgId, limit));
    }

    @PostMapping("/recall/{msgId}")
    public ApiResult<Boolean> recallMessage(@PathVariable String msgId) {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(messageService.recallByClientMsgId(msgId, userId));
    }

    /** 编辑消息内容（48小时内） */
    @PutMapping("/edit/{msgId}")
    public ApiResult<ImMessage> editMessage(
            @PathVariable String msgId,
            @RequestBody Map<String, String> body) {
        Long userId = userContext.getCurrentUserId();
        String newContent = body.get("content");
        return ApiResult.success(messageService.editMessage(msgId, userId, newContent));
    }

    /** 转发消息到多个目标会话 */
    @PostMapping("/forward")
    public ApiResult<Void> forwardMessage(@RequestBody Map<String, Object> body) {
        Long userId = userContext.getCurrentUserId();
        String msgId = (String) body.get("msgId");
        // 兼容前端发送字符串或数字格式的 roomId
        @SuppressWarnings("unchecked")
        List<Long> targetRoomIds = ((List<?>) body.get("targetRoomIds"))
                .stream()
                .map(obj -> obj instanceof Number ? ((Number) obj).longValue() : Long.parseLong(obj.toString()))
                .toList();
        messageService.forwardMessage(msgId, userId, targetRoomIds);
        return ApiResult.success();
    }

    /** 置顶消息 */
    @PostMapping("/pin/{msgId}")
    public ApiResult<Void> pinMessage(@PathVariable Long msgId) {
        Long userId = userContext.getCurrentUserId();
        messageService.pinMessage(msgId, userId);
        return ApiResult.success();
    }

    /** 取消置顶 */
    @DeleteMapping("/pin/{roomId}")
    public ApiResult<Void> unpinMessage(@PathVariable Long roomId) {
        Long userId = userContext.getCurrentUserId();
        messageService.unpinMessage(roomId, userId);
        return ApiResult.success();
    }

    /** 获取置顶消息 */
    @GetMapping("/pinned/{roomId}")
    public ApiResult<ImMessage> getPinnedMessage(@PathVariable Long roomId) {
        return ApiResult.success(messageService.getPinnedMessage(roomId));
    }

    @GetMapping("/search")
    public ApiResult<List<ImMessage>> searchMessages(
            @RequestParam String keyword,
            @RequestParam(required = false) Long roomId,
            @RequestParam(defaultValue = "50") int limit) {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(messageService.searchMessages(userId, keyword, roomId, limit));
    }

    /** 围绕指定消息加载上下文，用于搜索跳转定位 */
    @GetMapping("/around/{roomId}/{msgId}")
    public ApiResult<List<ImMessage>> getMessagesAround(
            @PathVariable Long roomId,
            @PathVariable Long msgId,
            @RequestParam(defaultValue = "25") int before,
            @RequestParam(defaultValue = "25") int after) {
        return ApiResult.success(messageService.getMessagesAround(roomId, msgId, before, after));
    }
}
