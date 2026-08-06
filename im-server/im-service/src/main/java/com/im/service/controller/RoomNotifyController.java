package com.im.service.controller;

import com.im.common.dto.ApiResult;
import com.im.service.entity.ImRoomNotify;
import com.im.service.mapper.ImRoomNotifyMapper;
import com.im.service.util.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/room")
@RequiredArgsConstructor
public class RoomNotifyController {

    private final ImRoomNotifyMapper roomNotifyMapper;
    private final UserContext userContext;

    @GetMapping("/{roomId}/notify")
    public ApiResult<Integer> getNotifySetting(@PathVariable Long roomId) {
        Long userId = userContext.getCurrentUserId();
        ImRoomNotify setting = roomNotifyMapper.selectOne(
            new LambdaQueryWrapper<ImRoomNotify>()
                .eq(ImRoomNotify::getUserId, userId)
                .eq(ImRoomNotify::getRoomId, roomId)
        );
        return ApiResult.success(setting != null ? setting.getNotifyType() : 0);
    }

    @PutMapping("/{roomId}/notify")
    public ApiResult<Void> setNotifySetting(@PathVariable Long roomId,
                                            @RequestBody Integer notifyType) {
        Long userId = userContext.getCurrentUserId();
        ImRoomNotify existing = roomNotifyMapper.selectOne(
            new LambdaQueryWrapper<ImRoomNotify>()
                .eq(ImRoomNotify::getUserId, userId)
                .eq(ImRoomNotify::getRoomId, roomId)
        );
        if (existing != null) {
            existing.setNotifyType(notifyType);
            roomNotifyMapper.updateById(existing);
        } else {
            ImRoomNotify setting = new ImRoomNotify();
            setting.setUserId(userId);
            setting.setRoomId(roomId);
            setting.setNotifyType(notifyType);
            roomNotifyMapper.insert(setting);
        }
        return ApiResult.success();
    }
}
