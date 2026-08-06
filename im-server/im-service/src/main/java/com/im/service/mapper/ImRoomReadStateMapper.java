package com.im.service.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.im.service.entity.ImRoomReadState;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ImRoomReadStateMapper extends BaseMapper<ImRoomReadState> {

    /** 查询某用户在某房间的未读消息数：最后已读消息ID之后的消息总数 */
    @Select("""
        SELECT COUNT(*) FROM im_message m
        WHERE m.receiver_id = #{roomId}
          AND m.sender_id != #{userId}
          AND m.is_delete = 0
          AND m.id > COALESCE((
              SELECT rs.last_read_id FROM im_room_read_state rs
              WHERE rs.user_id = #{userId} AND rs.room_id = #{roomId}
          ), 0)
    """)
    int countUnread(@Param("roomId") Long roomId, @Param("userId") Long userId);
}
