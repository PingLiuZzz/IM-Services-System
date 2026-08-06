package com.im.service.service;

import com.im.service.entity.ImMessage;

import java.util.List;

/**
 * 消息服务接口 —— 定义消息生命周期相关的所有核心业务操作。
 *
 * <p>消息在系统中的完整生命周期：
 * <ol>
 *   <li>客户端发送消息 → 服务端 saveMessage 入库</li>
 *   <li>服务端通过 WebSocket 实时推送给在线接收方 → status 更新为"已送达"</li>
 *   <li>接收方阅读消息 → 客户端发已读回执 → updateMessageStatus 更新为"已读"</li>
 *   <li>发送方撤回消息 → recallByClientMsgId（2 分钟内）</li>
 *   <li>发送方编辑消息 → editMessage（48 小时内）</li>
 *   <li>用户删除消息 → 逻辑删除（isDelete=1）</li>
 * </ol>
 *
 * <p>离线消息使用 Redis List 暂存，用户上线后批量拉取并清空。
 * 使用 Lua 脚本保证"读取 + 删除"的原子性，防止消息丢失或重复投递。
 *
 * @author im-service
 */
public interface IMessageService {

    /**
     * 保存消息到数据库并返回持久化后的消息对象。
     * 消息入库时 status 初始化为 0（已入库），等待 WebSocket 推送后更新为 1（已送达）。
     * 返回持久化后的对象是为了让调用方获取数据库自动生成的信息（如 id、createdAt）。
     */
    ImMessage saveMessage(ImMessage message);

    /**
     * 获取指定房间的历史消息（基于数据库 id 的分页游标查询）。
     * 使用消息 id 作为游标而非 offset 分页：
     * 游标分页在消息持续新增时不会出现偏移漂移（如翻页到中间时新消息插入导致数据重复）。
     *
     * @param roomId    房间 ID（私聊/群聊统一使用 receiverId）
     * @param lastMsgId 上一页最后一条消息的 id，首次传 null；用于作为游标起点（仅取 id 小于此值的消息）
     * @param limit     每页条数
     */
    List<ImMessage> getHistoryMessages(Long roomId, Long lastMsgId, int limit);

    /**
     * 获取私聊历史消息。
     * 私聊的 roomId = private_minId_maxId 格式的房间名对应的 room 的 id。
     * 当前实现复用 getHistoryMessages，与群聊历史消息查询逻辑一致。
     */
    List<ImMessage> getPrivateHistory(Long roomId, Long lastMsgId, int limit);

    /**
     * 更新消息状态（0=已入库, 1=已送达, 2=已读）。
     * 使用字段级更新（只 set id + status），避免全量更新带来的不必要数据覆盖风险。
     */
    void updateMessageStatus(Long msgId, int status);

    /**
     * 存储离线消息到 Redis List。
     * 使用 rightPush 保证消息按时间顺序存储（先进先出），用户上线时按序拉取。
     *
     * @param messageJson 消息的 JSON 字符串，存储完整的消息对象便于直接推送
     */
    void storeOfflineMessage(Long userId, String messageJson);

    /**
     * 获取并清空用户的离线消息队列。
     * 使用 Lua 脚本保证"获取 + 删除"的原子性：
     * 如果分成两步操作（先 range 再 delete），在高并发场景下可能出现消息丢失
     * （在 range 和 delete 之间收到新消息被误删）。
     */
    List<String> getOfflineMessages(Long userId);

    /**
     * 搜索消息记录（全文模糊匹配）。
     * 仅搜索文本消息（msgType=0），排除已撤回的消息（status=3）。
     * 按创建时间倒序排列，最近的消息排前面。
     *
     * @param roomId 可选：限定在指定房间内搜索，为 null 时搜索所有会话
     */
    List<ImMessage> searchMessages(Long userId, String keyword, Long roomId, int limit);

    /**
     * 撤回消息（按客户端 msgId 查找）。
     * 仅允许撤回 2 分钟内发送的消息，且只能撤回自己的消息。
     * 撤回后消息内容被替换为"[消息已撤回]"，status 设为 3。
     * 对接收方来说，修改 content 而非删除记录，确保前端已渲染的消息气泡可以原地更新为撤回提示。
     */
    boolean recallByClientMsgId(String clientMsgId, Long userId);

    /**
     * 编辑消息内容，仅允许编辑自己的消息且在 48 小时内。
     * 编辑后 editedAt 字段更新为当前时间，前端可以显示"已编辑"标记。
     * 48 小时的限制平衡了用户的修正需求和安全审计的溯源需求。
     */
    ImMessage editMessage(String msgId, Long userId, String newContent);

    /**
     * 转发消息到多个目标会话。
     * 转发时会创建新的消息记录，senderId 设置为转发者本人，
     * 同时在 forwardFrom 字段记录原消息发送者的昵称。
     * 支持同时转发到多个目标房间（群聊或私聊）。
     */
    void forwardMessage(String msgId, Long userId, List<Long> targetRoomIds);

    /**
     * 置顶消息到群聊房间。
     * 一个群同时只能有一条置顶消息，新的置顶操作会覆盖旧的。
     * 置顶信息存储在 im_chat_room 表的 pinnedMsgId / pinnedBy / pinnedAt 字段中。
     */
    void pinMessage(Long msgId, Long userId);

    /**
     * 取消房间的置顶消息。
     * 将 im_chat_room 表的 pinnedMsgId / pinnedBy / pinnedAt 三个字段清空。
     */
    void unpinMessage(Long roomId, Long userId);

    /**
     * 获取指定房间的置顶消息。
     * 如果房间没有置顶消息或置顶消息已被删除，返回 null。
     */
    ImMessage getPinnedMessage(Long roomId);

    /**
     * 围绕指定消息加载上下文：加载该消息前 before 条 + 该消息本身 + 后 after 条。
     * 按时间正序返回，前端可直接按序渲染。
     * 用于"定位到某条消息并展示上下文"的场景（如搜索消息点击跳转）。
     */
    List<ImMessage> getMessagesAround(Long roomId, Long targetMsgId, int before, int after);
}
