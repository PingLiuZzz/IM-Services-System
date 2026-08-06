package com.im.service.service;

import com.im.service.entity.ImUser;
import com.im.service.vo.CommonGroupVO;
import com.im.service.vo.FriendRequestStatusVO;
import com.im.service.vo.FriendRequestVO;
import com.im.service.vo.FriendVO;

import java.util.List;

/**
 * 好友服务接口 —— 定义好友关系和好友申请相关的核心业务操作。
 *
 * <p>核心业务流程：
 * <ol>
 *   <li>用户 A 向用户 B 发送好友申请（sendFriendRequest）</li>
 *   <li>用户 B 查看待处理申请列表（listPendingRequests）</li>
 *   <li>用户 B 同意或拒绝申请（acceptRequest / rejectRequest）</li>
 *   <li>同意后双方成为好友，可互发消息</li>
 * </ol>
 *
 * <p>好友关系是双向确认的（与 QQ/微信一致），而非单向关注模型。
 * 删除好友是双向操作：任一方删除后，双方的好友关系都断开。
 *
 * @author im-service
 */
public interface IFriendService {

    /**
     * 搜索用户（用于添加好友时的搜索）。
     * 需要 currentUserId 以判断搜索结果与当前用户的好友关系状态
     * （如标注"已是好友"、"已发送申请"）。
     */
    List<ImUser> searchUsers(String keyword, Long currentUserId, int limit);

    /**
     * 发送好友申请。
     * 发送前需检查目标用户的隐私设置（whoCanAddMe）是否允许。
     * 不允许向已经是好友的用户重复发送申请。
     *
     * @param message 申请附言，可为空
     */
    void sendFriendRequest(Long fromUserId, Long toUserId, String message);

    /**
     * 获取待处理的好友申请列表（对方发给我的，状态为待审批的）。
     * 按申请时间倒序排列，最新的申请在最前。
     */
    List<FriendRequestVO> listPendingRequests(Long userId);

    /**
     * 同意好友申请。
     * 通过后创建双向好友关系（在 im_friend 表中插入一条记录），
     * 并更新申请记录状态为"已同意"。
     *
     * @param currentUserId 当前登录用户（即申请接收者），用于权限校验
     * @throws BusinessException 当申请不属于当前用户时抛出（防止越权操作）
     */
    void acceptRequest(Long requestId, Long currentUserId);

    /**
     * 拒绝好友申请。
     * 拒绝后仅更新申请记录状态为"已拒绝"，不创建好友关系。
     *
     * @param currentUserId 当前登录用户（即申请接收者），用于权限校验
     */
    void rejectRequest(Long requestId, Long currentUserId);

    /**
     * 获取当前用户的所有好友列表。
     * 由于 im_friend 表使用单向存储（userId/friendId 不分方向），
     * 查询需要 OR 条件：userId = 当前用户 OR friendId = 当前用户。
     * 返回结果包含好友的用户信息和备注名。
     */
    List<FriendVO> listFriends(Long userId);

    /**
     * 删除好友（双向删除）。
     * 删除 im_friend 表中的好友关系记录后，双方都不再是好友。
     * 一方删除后另一方的好友列表也会自动更新（因为 im_friend 只存一条记录）。
     */
    void deleteFriend(Long userId, Long friendId);

    /**
     * 判断两个用户是否为好友关系。
     * 用于隐私权限验证（查看手机号、最后在线时间时），
     * 以及消息发送前的权限校验。
     */
    boolean areFriends(Long userIdA, Long userIdB);

    /**
     * 获取当前用户的在线好友列表。
     * 用于前端好友列表页展示在线状态（绿色/灰色小圆点），
     * 通过 Redis 的在线状态信息过滤出当前在线的好友。
     */
    List<FriendVO> getOnlineFriends(Long userId);

    /**
     * 获取两个用户的共同群聊数量。
     * 用于限制"仅共同群聊成员可添加好友"的隐私策略判断。
     */
    int getCommonGroupCount(Long userIdA, Long userIdB);

    /**
     * 获取两个用户的共同群聊详情列表。
     * 用于展示共同群聊信息，帮助用户判断是否要添加对方为好友。
     */
    List<CommonGroupVO> getCommonGroups(Long userIdA, Long userIdB);

    /**
     * 获取两个用户之间的好友申请状态。
     * 返回当前是否有待处理的申请、谁发起的、申请状态等，
     * 用于前端用户资料页面的"添加好友"按钮状态展示。
     */
    FriendRequestStatusVO getFriendRequestStatus(Long currentUserId, Long targetUserId);
}
