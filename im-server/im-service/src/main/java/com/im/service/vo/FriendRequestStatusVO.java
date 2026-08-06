package com.im.service.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FriendRequestStatusVO {
    /** 0=无请求, 1=我发出的待处理, 2=我收到的待处理 */
    private Integer status;
    private Long requestId;
}
