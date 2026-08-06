package com.im.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.im.common.exception.BusinessException;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImMessage;
import com.im.service.entity.ImUser;
import com.im.service.mapper.ImChatRoomMapper;
import com.im.service.mapper.ImMessageMapper;
import com.im.service.service.IMessageService;
import com.im.netty.event.ForwardMessageEvent;
import com.im.service.service.IUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 消息服务实现类 —— 消息生命周期管理的核心实现。
 *
 * <p>关键设计决策：
 * <ul>
 *   <li><b>游标分页 vs offset 分页</b>：历史消息查询使用消息 ID 作为游标，
 *       而非传统的 offset/limit。游标分页在消息持续新增时不会出现"新消息插入导致重复"的漂移问题，
 *       且数据库索引友好（id 是聚集索引，天然适合范围查询）。</li>
 *   <li><b>离线消息原子性</b>：使用 Redis Lua 脚本实现"读取并删除"的操作原子性，
 *       防止在高并发场景下（用户同时从多端登录）的竞态条件导致消息丢失或重复投递。</li>
 *   <li><b>撤回 vs 删除</b>：撤回消息替换内容为"[消息已撤回]"而非物理删除，
 *       这样接收方已渲染的消息气泡可以在原地更新为撤回提示，用户体验更流畅。</li>
 *   <li><b>转发消息的 WebSocket 路由</b>：私聊转发时 receiverId（WebSocket 推送目标）
 *       需要从 roomId 解析为对方的 userId，因为 WebSocket 层的 sendToUser 是按 userId 路由的。</li>
 *   <li><b>引用快照的惰性填充</b>：replyToSnapshot 不持久化到数据库，
 *       在查询历史消息时通过 enrichReplySnapshots 批量填充，
 *       保证引用信息与被引用消息始终一致（如果被引用消息被编辑/撤回，快照也会相应更新）。</li>
 *   <li><b>编辑消息的 48 小时窗口</b>：兼顾用户修正错别字的合理需求和信息审计的溯源需要，
 *       超过 48 小时的消息不允许编辑（可转发后重新发送）。</li>
 *   <li><b>撤回消息的 2 分钟窗口</b>：参考微信的产品设计，
 *       足够让用户撤回误发送的消息，又不会让对话内容被大量回溯篡改。</li>
 * </ul>
 *
 * @author im-service
 */
@Slf4j
@Service("messageService")
@RequiredArgsConstructor
public class MessageServiceImpl implements IMessageService {

    private final ImMessageMapper messageMapper;
    private final ImChatRoomMapper chatRoomMapper;
    /** Redis 用于离线消息队列存储和在线状态管理 */
    private final StringRedisTemplate redisTemplate;
    /** 用户服务，用于获取发送者/接收者信息 */
    private final IUserService userService;
    /** Spring 事件发布器，用于解耦 WebSocket 消息推送 */
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public ImMessage saveMessage(ImMessage message) {
        // 消息入库时状态初始化为 0（已入库），
        // 随后由 WebSocket 推送成功后回调更新为 1（已送达）
        message.setStatus(0);
        messageMapper.insert(message);
        return message;
    }

    @Override
    public List<ImMessage> getHistoryMessages(Long roomId, Long lastMsgId, int limit) {
        // 使用消息 ID 作为游标：查询 id < lastMsgId 的记录，
        // 保证即使有新消息持续插入，翻页也不会出现重复数据
        LambdaQueryWrapper<ImMessage> wrapper = new LambdaQueryWrapper<ImMessage>()
                .eq(ImMessage::getReceiverId, roomId)
                .orderByDesc(ImMessage::getCreatedAt)
                .last("LIMIT " + limit);
        if (lastMsgId != null && lastMsgId > 0) {
            wrapper.lt(ImMessage::getId, lastMsgId);
        }
        List<ImMessage> messages = messageMapper.selectList(wrapper);
        // 批量填充引用消息快照，避免前端因分页边界找不到被引用消息
        enrichReplySnapshots(messages);
        return messages;
    }

    @Override
    public List<ImMessage> getPrivateHistory(Long roomId, Long lastMsgId, int limit) {
        // 私聊历史消息与群聊共享同一查询逻辑，roomId 统一充当 receiverId
        return getHistoryMessages(roomId, lastMsgId, limit);
    }

    @Override
    public void updateMessageStatus(Long msgId, int status) {
        // 字段级更新：只更新 status 字段，避免覆盖消息内容
        ImMessage message = new ImMessage();
        message.setId(msgId);
        message.setStatus(status);
        messageMapper.updateById(message);
    }

    @Override
    public void storeOfflineMessage(Long userId, String messageJson) {
        // 使用 Redis List 的 rightPush 实现先进先出队列，
        // 用户上线后按发送时间顺序拉取离线消息
        // Key 格式：im:offline:{userId}，与 getOfflineMessages 保持一致
        redisTemplate.opsForList().rightPush("im:offline:" + userId, messageJson);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> getOfflineMessages(Long userId) {
        String key = "im:offline:" + userId;

        // 使用 Lua 脚本保证原子性：先获取所有消息，再删除 key
        // 避免 range 和 delete 之间的竞态条件导致消息丢失
        String luaScript = """
                local messages = redis.call('LRANGE', KEYS[1], 0, -1)
                redis.call('DEL', KEYS[1])
                return messages
                """;

        DefaultRedisScript<List> script = new DefaultRedisScript<>(luaScript, List.class);
        List<String> result = redisTemplate.execute(script, List.of(key));

        return result != null ? result : List.of();
    }

    @Override
    public List<ImMessage> searchMessages(Long userId, String keyword, Long roomId, int limit) {
        log.info("搜索消息: userId={}, keyword={}, roomId={}, limit={}", userId, keyword, roomId, limit);
        // 只搜索文本消息（msgType=0），排除已撤回的消息（status=3）
        // 非文本消息（图片/文件/语音）的内容是占位符，搜索没有意义
        // 已撤回的消息内容已替换为"[消息已撤回]"，也不应该出现在搜索结果中
        LambdaQueryWrapper<ImMessage> wrapper = new LambdaQueryWrapper<ImMessage>()
                .like(ImMessage::getContent, keyword)
                .eq(ImMessage::getMsgType, 0)
                .ne(ImMessage::getStatus, 3);
        if (roomId != null) {
            wrapper.eq(ImMessage::getReceiverId, roomId);
        }
        wrapper.orderByDesc(ImMessage::getCreatedAt)
                .last("LIMIT " + limit);
        List<ImMessage> results = messageMapper.selectList(wrapper);
        log.info("搜索结果数: {}", results.size());
        return results;
    }

    @Override
    public boolean recallByClientMsgId(String clientMsgId, Long userId) {
        // 按客户端 msgId 查找，兼容历史消息（回退尝试数据库 id）
        ImMessage msg = findByClientMsgId(clientMsgId);
        if (msg == null) throw new BusinessException(404, "消息不存在");
        // 权限校验：只能撤回自己发送的消息
        if (!msg.getSenderId().equals(userId)) throw new BusinessException(403, "只能撤回自己的消息");
        // 时间限制：2 分钟窗口期（参考微信的产品设计）
        if (msg.getCreatedAt().plusMinutes(2).isBefore(LocalDateTime.now())) {
            throw new BusinessException(400, "消息已超过 2 分钟，无法撤回");
        }
        // 不物理删除消息，而是替换内容+修改状态，
        // 接收方前端已经渲染的消息气泡可以原地更新为"[消息已撤回]"
        msg.setContent("[消息已撤回]");
        msg.setStatus(3);
        messageMapper.updateById(msg);
        return true;
    }

    @Override
    public ImMessage editMessage(String msgId, Long userId, String newContent) {
        ImMessage msg = findByClientMsgId(msgId);
        if (msg == null) throw new BusinessException(404, "消息不存在");
        // 权限校验：只能编辑自己的消息
        if (!msg.getSenderId().equals(userId)) throw new BusinessException(403, "只能编辑自己的消息");
        // 时间限制：48 小时内可编辑，兼顾修改需求和审计需求
        if (msg.getCreatedAt().plusHours(48).isBefore(LocalDateTime.now())) {
            throw new BusinessException(400, "消息已超过 48 小时，无法编辑");
        }
        msg.setContent(newContent);
        // editedAt 非 null 时前端显示"已编辑"标记
        msg.setEditedAt(LocalDateTime.now());
        messageMapper.updateById(msg);
        return msg;
    }

    @Override
    public void forwardMessage(String msgId, Long userId, List<Long> targetRoomIds) {
        ImMessage original = findByClientMsgId(msgId);
        if (original == null) throw new BusinessException(404, "原消息不存在");

        // 获取原消息发送者的昵称，用于前端展示"转发自 xxx"
        ImUser sender = userService.getUserById(original.getSenderId());
        String senderName = sender != null ? sender.getNickname() : "";

        for (Long roomId : targetRoomIds) {
            // 查询目标房间，确定实际 chatType
            ImChatRoom targetRoom = chatRoomMapper.selectById(roomId);
            int targetChatType = targetRoom != null && targetRoom.getRoomType() == 1 ? 1 : 0;

            // 创建新的消息记录，senderId 设为转发者本人
            ImMessage forwardMsg = new ImMessage();
            forwardMsg.setSenderId(userId);
            forwardMsg.setReceiverId(roomId);
            forwardMsg.setChatType(targetChatType);
            forwardMsg.setContent(original.getContent());
            forwardMsg.setMsgType(original.getMsgType());
            forwardMsg.setStatus(0);
            // 标记为转发消息，方便前端展示转发样式
            forwardMsg.setForwarded(1);
            forwardMsg.setForwardFrom(senderName);
            messageMapper.insert(forwardMsg);

            // 通过 WebSocket 实时推送到目标会话
            // 私聊时 receiverId 应为对方的 userId 而非 roomId，以便 sendToUser 正确投递
            Long wsReceiverId = roomId;
            if (targetChatType == 0 && targetRoom != null) {
                Long peerId = resolvePrivatePeerId(targetRoom.getName(), userId);
                if (peerId != null) wsReceiverId = peerId;
            }
            // 使用 Spring 事件机制解耦：消息服务只发布事件，
            // WebSocket 推送逻辑由独立的事件监听器处理
            Map<String, Object> msgData = new HashMap<>();
            msgData.put("id", forwardMsg.getId());
            msgData.put("msgId", forwardMsg.getMsgId());
            msgData.put("senderId", userId);
            msgData.put("receiverId", wsReceiverId);
            msgData.put("chatType", targetChatType);
            msgData.put("content", forwardMsg.getContent());
            msgData.put("msgType", forwardMsg.getMsgType());
            msgData.put("forwarded", 1);
            msgData.put("forwardFrom", senderName);
            msgData.put("createdAt", forwardMsg.getCreatedAt() != null
                    ? forwardMsg.getCreatedAt().toString() : LocalDateTime.now().toString());
            eventPublisher.publishEvent(new ForwardMessageEvent(this, msgData));
        }
    }

    /**
     * 从私聊房间名 private_minId_maxId 中解析出对方用户 ID。
     * 房间名由两个用户 ID 排序后拼接而成，因此只需取不等于 myUserId 的那个 ID。
     */
    private Long resolvePrivatePeerId(String roomName, Long myUserId) {
        if (roomName == null || myUserId == null) return null;
        String[] parts = roomName.split("_");
        if (parts.length == 3) {
            try {
                Long a = Long.parseLong(parts[1]);
                Long b = Long.parseLong(parts[2]);
                return a.equals(myUserId) ? b : a;
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    @Override
    public void pinMessage(Long msgId, Long userId) {
        // 先验证消息存在，防止置顶不存在的消息
        ImMessage msg = messageMapper.selectById(msgId);
        if (msg == null) throw new BusinessException(404, "消息不存在");

        // 将置顶信息写入聊天室记录而非消息表：
        // 一个群同时只能置顶一条消息，放在房间表里可以通过字段约束简单实现，
        // 无需在消息表加 isPinned 字段（那样取消置顶需要更新两条记录）
        chatRoomMapper.update(null, new LambdaUpdateWrapper<ImChatRoom>()
                .eq(ImChatRoom::getId, msg.getReceiverId())
                .set(ImChatRoom::getPinnedMsgId, msgId)
                .set(ImChatRoom::getPinnedBy, userId)
                .set(ImChatRoom::getPinnedAt, LocalDateTime.now()));
    }

    @Override
    public void unpinMessage(Long roomId, Long userId) {
        // 清空房间的置顶字段，一条 update 即可移除置顶
        chatRoomMapper.update(null, new LambdaUpdateWrapper<ImChatRoom>()
                .eq(ImChatRoom::getId, roomId)
                .set(ImChatRoom::getPinnedMsgId, null)
                .set(ImChatRoom::getPinnedBy, null)
                .set(ImChatRoom::getPinnedAt, null));
    }

    @Override
    public ImMessage getPinnedMessage(Long roomId) {
        // 先从房间表获取置顶消息 ID，再去消息表查具体内容
        // 两步查询而非 JOIN 的原因：房间表频繁被修改（成员变动），
        // 消息表数据量大，JOIN 查询性能较差
        ImChatRoom room = chatRoomMapper.selectById(roomId);
        if (room == null || room.getPinnedMsgId() == null) return null;
        return messageMapper.selectById(room.getPinnedMsgId());
    }

    @Override
    public List<ImMessage> getMessagesAround(Long roomId, Long targetMsgId, int before, int after) {
        // 查询目标消息之前的 before 条消息（先按时间倒序取，再反转为正序）
        List<ImMessage> beforeMessages = messageMapper.selectList(
                new LambdaQueryWrapper<ImMessage>()
                        .eq(ImMessage::getReceiverId, roomId)
                        .lt(ImMessage::getId, targetMsgId)
                        .ne(ImMessage::getStatus, 3)  // 排除已撤回的消息
                        .orderByDesc(ImMessage::getCreatedAt)
                        .last("LIMIT " + before)
        );
        Collections.reverse(beforeMessages);

        // 目标消息本身
        ImMessage target = messageMapper.selectById(targetMsgId);

        // 查询目标消息之后的 after 条消息
        List<ImMessage> afterMessages = messageMapper.selectList(
                new LambdaQueryWrapper<ImMessage>()
                        .eq(ImMessage::getReceiverId, roomId)
                        .gt(ImMessage::getId, targetMsgId)
                        .ne(ImMessage::getStatus, 3)  // 排除已撤回的消息
                        .orderByAsc(ImMessage::getCreatedAt)
                        .last("LIMIT " + after)
        );

        // 按时间正序组装：之前的消息 → 目标消息 → 之后的消息
        List<ImMessage> result = new ArrayList<>(beforeMessages);
        if (target != null) result.add(target);
        result.addAll(afterMessages);
        enrichReplySnapshots(result);
        return result;
    }

    /**
     * 批量为带有 replyTo 的消息填充引用快照（发送者ID/昵称、内容预览）。
     * 通过两次批量查询（消息表、用户表）避免 N+1 问题，且不持久化快照到数据库。
     * 使用 LinkedHashMap 保证字段顺序，与前端解析约定一致。
     */
    private void enrichReplySnapshots(List<ImMessage> messages) {
        if (messages == null || messages.isEmpty()) return;

        // 收集所有需要查询的被引用消息 ID（去重）
        Set<Long> replyToIds = messages.stream()
                .map(ImMessage::getReplyTo)
                .filter(id -> id != null && id > 0)
                .collect(Collectors.toSet());
        if (replyToIds.isEmpty()) return;

        // 批量查询被引用的消息（一次 SQL 替代 N 次）
        List<ImMessage> referencedMessages = messageMapper.selectBatchIds(replyToIds);
        Map<Long, ImMessage> referencedById = new HashMap<>();
        for (ImMessage ref : referencedMessages) {
            referencedById.put(ref.getId(), ref);
        }

        // 批量查询被引用消息的发送者，避免 N+1 问题：
        // 如果每条消息单独查发送者，100 条消息就是 100 次用户查询
        Set<Long> senderIds = referencedMessages.stream()
                .map(ImMessage::getSenderId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, String> senderNameById = new HashMap<>();
        if (!senderIds.isEmpty()) {
            List<ImUser> users = userService.getUsersByIds(new ArrayList<>(senderIds));
            for (ImUser user : users) {
                senderNameById.put(user.getId(), user.getNickname());
            }
        }

        // 为每条有回复引用的消息填充快照
        for (ImMessage msg : messages) {
            Long replyTo = msg.getReplyTo();
            if (replyTo == null) continue;
            ImMessage ref = referencedById.get(replyTo);
            if (ref == null) continue;
            // 使用 LinkedHashMap 保证 key 顺序：senderId → senderName → text
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("senderId", ref.getSenderId());
            snapshot.put("senderName", senderNameById.getOrDefault(ref.getSenderId(), ""));
            snapshot.put("text", buildPreviewText(ref));
            msg.setReplyToSnapshot(snapshot);
        }
    }

    /**
     * 根据消息类型生成引用预览文本。
     * 非文本消息显示类型标签（如"[图片]"），文本消息显示原始内容截断。
     * 与前端 formatMessagePreview 函数保持一致的规则。
     */
    private String buildPreviewText(ImMessage msg) {
        Integer msgType = msg.getMsgType();
        if (msgType == null) return msg.getContent() == null ? "" : msg.getContent();
        return switch (msgType) {
            case 1 -> "[图片]";
            case 2 -> "[文件]";
            case 3 -> "[语音消息]";
            case 4 -> "[视频]";
            default -> msg.getContent() == null ? "" : msg.getContent();
        };
    }

    /**
     * 按客户端 msgId 查找消息。
     * 优先按 msgId（客户端 UUID）匹配，未找到时回退尝试按数据库 id 匹配。
     * 这种双路径设计兼顾了新消息（使用客户端 msgId）和历史消息（可能未存储 msgId）两种场景。
     */
    private ImMessage findByClientMsgId(String clientMsgId) {
        ImMessage msg = messageMapper.selectOne(
                new LambdaQueryWrapper<ImMessage>().eq(ImMessage::getMsgId, clientMsgId));
        if (msg != null) return msg;

        // 回退：尝试将传入的 ID 解析为数据库数字 ID（兼容历史消息）
        try {
            Long dbId = Long.parseLong(clientMsgId);
            return messageMapper.selectById(dbId);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
