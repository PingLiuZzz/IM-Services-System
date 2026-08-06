package com.im.service.controller;

import com.im.common.dto.ApiResult;
import com.im.service.dto.SendFriendRequestDTO;
import com.im.service.entity.ImUser;
import com.im.service.service.IFriendService;
import com.im.service.util.UserContext;
import com.im.service.vo.CommonGroupVO;
import com.im.service.vo.FriendRequestStatusVO;
import com.im.service.vo.FriendRequestVO;
import com.im.service.vo.FriendVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/friend")
@RequiredArgsConstructor
public class FriendController {

    private final IFriendService friendService;
    private final UserContext userContext;

    @GetMapping("/search")
    public ApiResult<List<ImUser>> searchUsers(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "20") int limit) {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(friendService.searchUsers(keyword, userId, limit));
    }

    @PostMapping("/request")
    public ApiResult<Void> sendRequest(@Valid @RequestBody SendFriendRequestDTO dto) {
        Long userId = userContext.getCurrentUserId();
        friendService.sendFriendRequest(userId, dto.getToUserId(), dto.getMessage());
        return ApiResult.success();
    }

    @GetMapping("/request/pending")
    public ApiResult<List<FriendRequestVO>> listPendingRequests() {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(friendService.listPendingRequests(userId));
    }

    @PostMapping("/request/{requestId}/accept")
    public ApiResult<Void> acceptRequest(@PathVariable Long requestId) {
        Long userId = userContext.getCurrentUserId();
        friendService.acceptRequest(requestId, userId);
        return ApiResult.success();
    }

    @PostMapping("/request/{requestId}/reject")
    public ApiResult<Void> rejectRequest(@PathVariable Long requestId) {
        Long userId = userContext.getCurrentUserId();
        friendService.rejectRequest(requestId, userId);
        return ApiResult.success();
    }

    @GetMapping("/list")
    public ApiResult<List<FriendVO>> listFriends() {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(friendService.listFriends(userId));
    }

    @DeleteMapping("/{friendId}")
    public ApiResult<Void> deleteFriend(@PathVariable Long friendId) {
        Long userId = userContext.getCurrentUserId();
        friendService.deleteFriend(userId, friendId);
        return ApiResult.success();
    }

    @GetMapping("/online")
    public ApiResult<List<FriendVO>> listOnlineFriends() {
        Long userId = userContext.getCurrentUserId();
        return ApiResult.success(friendService.getOnlineFriends(userId));
    }

    @GetMapping("/common-groups/{userId}")
    public ApiResult<List<CommonGroupVO>> getCommonGroups(@PathVariable Long userId) {
        Long currentUserId = userContext.getCurrentUserId();
        return ApiResult.success(friendService.getCommonGroups(currentUserId, userId));
    }

    @GetMapping("/request/status/{userId}")
    public ApiResult<FriendRequestStatusVO> getFriendRequestStatus(@PathVariable Long userId) {
        Long currentUserId = userContext.getCurrentUserId();
        return ApiResult.success(friendService.getFriendRequestStatus(currentUserId, userId));
    }
}
