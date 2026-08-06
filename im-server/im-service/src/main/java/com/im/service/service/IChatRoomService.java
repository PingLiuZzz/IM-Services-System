package com.im.service.service;

import com.im.service.entity.ImChatRoom;

import java.util.List;

public interface IChatRoomService {

    List<ImChatRoom> listPublicRooms(Long userId);

    List<ImChatRoom> listUserRooms(Long userId);

    void joinRoom(Long roomId, Long userId);

    ImChatRoom getOrCreatePrivateRoom(Long userIdA, Long userIdB);

    List<Long> getRoomMemberIds(Long roomId);

    ImChatRoom getRoom(Long roomId);

    void cacheRoomMember(Long roomId, Long userId);

    void removeRoomMemberCache(Long roomId, Long userId);

    void leaveRoom(Long roomId, Long userId);

    void markAsRead(Long roomId, Long userId, Long lastReadMsgId);

    void hideRoom(Long roomId, Long userId);

    void unhideRoom(Long roomId, Long userId);

    List<ImChatRoom> listHiddenRooms(Long userId);
}
