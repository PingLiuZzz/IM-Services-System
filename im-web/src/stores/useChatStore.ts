/**
 * 聊天会话状态管理 (useChatStore)
 *
 * 【核心职责】
 * 本 Store 是整个 IM 前端架构中的"会话中枢"，负责：
 * 1. 管理会话列表（conversations）—— 合并公共房间 + 用户房间，统一视图
 * 2. 管理当前激活会话的消息流（messages）—— 懒加载历史 + 实时追加
 * 3. 多设备同步的关键中间层：未读计数、置顶状态、好友名称缓存均通过 localStorage 持久化
 *
 * 【数据流】
 * 登录成功 → fetchRooms() 拉取房间列表 → 从 localStorage 恢复置顶/未读状态
 *   → 恢复上次激活会话 → loadHistory() 拉取历史消息
 *   → WebSocket 实时消息 arrival → incrementUnread/addMessage → 更新会话排序
 *
 * 【与其它 Store 的关系】
 * - useUserStore：获取当前用户 userId，用于构造 localStorage key 和解析私聊对方 ID
 * - useFriendStore：获取好友列表，用于私聊会话中解析对方的显示名称
 * - useConnectionStore：不直接耦合，通过 WebSocket composable 间接驱动
 */
import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import type { ChatRoom, ChatMessage, Conversation } from '@/types'
import { getPublicRooms, getUserRooms, getHistory, getOrCreatePrivateRoom, markRoomAsRead } from '@/api/chat'
import { useUserStore } from './useUserStore'
import { useFriendStore } from './useFriendStore'

// 当前用户最后激活的会话 roomId
const ACTIVE_ROOM_KEY = 'im_active_room_id'
// 置顶会话 ID 集合，key 包含 userId 实现多账号隔离
const PINNED_ROOMS_KEY_PREFIX = 'im_pinned_rooms'
// 未读计数持久化 key，key 包含 userId 实现多账号隔离
const UNREAD_KEY_PREFIX = 'im_unread_rooms'
// 好友显示名称缓存，用于删除好友后仍能显示对方名称
const CACHED_NAMES_KEY = 'im_cached_names'

/** localStorage 持久化好友名称缓存（key: friendId, value: 显示名称）
 *  【为什么做】删除好友后好友列表不再包含该用户，但聊天记录中仍需显示对方名称。
 *  因此独立维护一个 key-value 缓存，与好友关系解耦。 */
function saveCachedName(friendId: string, name: string): void {
  try {
    const raw = localStorage.getItem(CACHED_NAMES_KEY)
    const map: Record<string, string> = raw ? JSON.parse(raw) : {}
    map[friendId] = name
    localStorage.setItem(CACHED_NAMES_KEY, JSON.stringify(map))
  } catch { /* localStorage 可能被禁用或配额满，忽略写入失败，不影响核心功能 */ }
}

function loadCachedName(friendId: string): string | null {
  try {
    const raw = localStorage.getItem(CACHED_NAMES_KEY)
    if (!raw) return null
    const map: Record<string, string> = JSON.parse(raw)
    return map[friendId] || null
  } catch { return null }
}

/**
 * 未读条目数据结构
 * 【为什么设计成对象而非纯数字】旧版本未读数只存 number，新版本需要附带 friendId
 * 以便在房间列表尚未加载时就能通过 friendId 恢复私聊会话（见 fetchRooms 中的回退逻辑）。
 */
interface UnreadEntry {
  count: number
  friendId?: string
}

/**
 * 解析未读条目，兼容旧格式（number）和新格式（object）
 * 【为什么做兼容】用户可能从旧版本升级，localStorage 中残留纯数字格式的未读数据，
 * 不做兼容会导致升级后未读计数丢失。
 */
function parseUnreadEntry(raw: unknown): UnreadEntry {
  if (typeof raw === 'number') return { count: raw }
  if (raw && typeof raw === 'object') return raw as UnreadEntry
  return { count: 0 }
}

/**
 * 归一化后端返回的消息字段
 * 【为什么做归一化】Java 后端使用 Integer 类型表示 forwarded 字段，
 * JSON 序列化后是 0/1 而非 true/false，前端需要统一转为 boolean 以方便条件判断。
 */
function normalizeMessage(msg: ChatMessage): ChatMessage {
  if (msg.forwarded != null && typeof msg.forwarded !== 'boolean') {
    msg.forwarded = !!msg.forwarded
  }
  return msg
}

export const useChatStore = defineStore('chat', () => {
  const conversations = ref<Conversation[]>([])
  const activeRoomId = ref<string | null>(null)
  const messages = ref<ChatMessage[]>([])
  const loading = ref(false)

  /**
   * 请求版本号，用于防止快速切换聊天室时的竞态条件（Race Condition）
   * 【为什么需要版本号】用户快速点击切换多个会话时，网络请求返回顺序不可控。
   * 不加以控制会导致旧请求的响应覆盖新请求的响应，显示错误的聊天记录。
   * 通过递增版本号并在回调中校验，丢弃过期响应。
   */
  let loadHistoryVersion = 0

  /**
   * 监听 activeRoomId 变化，自动持久化到 localStorage
   * 【为什么做持久化】用户刷新页面或重新登录后应恢复到上次浏览的会话，
   * 避免每次都需要重新查找会话入口。
   */
  watch(activeRoomId, (newVal) => {
    if (newVal) {
      localStorage.setItem(ACTIVE_ROOM_KEY, newVal)
    } else {
      localStorage.removeItem(ACTIVE_ROOM_KEY)
    }
  })

  /**
   * 拉取会话列表
   * 【触发时机】登录成功后由 App.vue 调用
   * 【数据流】并发拉取公共房间 + 用户房间 → 合并去重 → 恢复 localStorage 中的置顶/未读状态
   *         → 恢复上次激活的会话 → 加载历史消息
   * 【边界处理】未读条目中 roomId 可能不在当前 API 返回列表中（如因为 API 分页截断），
   *           此时通过 friendId 调用 getOrCreatePrivateRoom 尝试恢复会话，
   *           确保未读计数不丢失。
   */
  async function fetchRooms() {
    const userStore = useUserStore()
    try {
      const [publicRes, userRes] = await Promise.all([
        getPublicRooms(),
        getUserRooms(userStore.userInfo!.userId),
      ])
      const allRooms: ChatRoom[] = [
        ...publicRes.data.data,
        ...userRes.data.data,
      ]
      // 用 Map 按 string ID 去重：后端返回的 id 可能是 number 或 string，统一用 String() 做 key
      const uniqueMap = new Map(allRooms.map((r: ChatRoom) => [String(r.id), r]))
      console.log('[diagnose] API返回房间:', allRooms.map((r: ChatRoom) => ({ id: String(r.id), name: r.name, roomType: r.roomType, rawId: r.id, rawIdType: typeof r.id })))

      // 从 localStorage 读取置顶状态（使用当前用户 ID 构造 key，实现多账号隔离）
      const userId = userStore.userInfo!.userId
      const pinnedKey = `${PINNED_ROOMS_KEY_PREFIX}_${userId}`
      let pinnedRooms: Set<string>
      try {
        const data = localStorage.getItem(pinnedKey)
        pinnedRooms = data ? new Set(JSON.parse(data)) : new Set()
      } catch {
        pinnedRooms = new Set()
      }

      // 从 localStorage 恢复未读计数（兼容旧格式 number 和新格式 {count, friendId}）
      const unreadKey = `${UNREAD_KEY_PREFIX}_${userId}`
      let rawUnreadMap: Record<string, unknown> = {}
      try {
        const data = localStorage.getItem(unreadKey)
        if (data) rawUnreadMap = JSON.parse(data)
      } catch { /* 忽略损坏数据 */ }
      const unreadEntries: Record<string, UnreadEntry> = {}
      for (const [key, val] of Object.entries(rawUnreadMap)) {
        unreadEntries[key] = parseUnreadEntry(val)
      }
      console.log('[unread] restore from localStorage:', unreadKey, JSON.stringify(unreadEntries))

      // 先构建会话列表，再逐一恢复未读
      const roomList = Array.from(uniqueMap.values())
      const matchedUnreadKeys = new Set<string>()

      conversations.value = roomList
        .map(room => {
          const rid = String(room.id)
          const conv = roomToConversation(room, userStore.userInfo!.userId)
          // 恢复置顶状态
          conv.pinned = pinnedRooms.has(rid)
          const entry = unreadEntries[rid]
          /**
           * 恢复未读计数：以服务端为基准，取 localStorage 与内存中的较大值
           * 【防幻读策略】服务端返回 unreadCount=0 表示用户已读，
           * 此时本地缓存的未读数据可能是过期的（如 Edge tab 休眠期间 markRoomAsRead 失败），
           * 不应恢复。只有服务端也确认有未读时，才取本地与内存的最大值。
           */
          const serverUnread = conv.unreadCount ?? 0
          const savedCount = entry?.count ?? 0
          const existing = conversations.value.find(c => String(c.id) === rid)
          const memUnread = existing?.unreadCount ?? 0
          if (serverUnread > 0) {
            // 服务端确认有未读，取三者最大值
            conv.unreadCount = Math.max(serverUnread, savedCount, memUnread)
          } else if (memUnread > 0) {
            // 服务端为 0 但内存中有未读（本次会话 WebSocket 实时累加、尚未同步到服务端的）
            conv.unreadCount = memUnread
          } else {
            // 服务端为 0 且内存为 0，不恢复 localStorage 的过期数据
            conv.unreadCount = 0
          }
          if (entry) {
            matchedUnreadKeys.add(rid)
          }
          if (entry || conv.unreadCount > 0) {
            console.log('[unread] room:', rid, 'typeof room.id:', typeof room.id, 'saved:', savedCount, '→ unreadCount:', conv.unreadCount)
          }
          return conv
        })
        .sort(sortByLastMessage)

      // 检测未匹配的未读条目：尝试通过 friendId 恢复房间
      const unmatchedKeys = Object.keys(unreadEntries).filter(k => !matchedUnreadKeys.has(k))
      if (unmatchedKeys.length > 0) {
        console.warn('[unread] 未匹配的未读条目:', unmatchedKeys,
          '| API房间ID列表:', roomList.map(r => `${String(r.id)}(type:${typeof r.id})`))
        // 尝试通过 friendId 调用 getOrCreatePrivateRoom 恢复房间
        for (const unmatchedRoomId of unmatchedKeys) {
          const entry = unreadEntries[unmatchedRoomId]
          if (entry.count > 0 && entry.friendId) {
            try {
              const res = await getOrCreatePrivateRoom(entry.friendId)
              const room = res.data.data
              const rid = String(room.id)
              // 如果恢复后的 roomId 与不匹配的 roomId 不同，说明是重复房间问题已修复
              const conv: Conversation = {
                id: rid, name: room.name, roomType: 2,
                creatorId: String(room.creatorId), memberCount: room.memberCount,
                avatar: room.avatar || '', announcement: room.announcement || '',
                status: room.status, unreadCount: entry.count, pinned: false,
                friendId: entry.friendId,
              }
              if (!conversations.value.some(c => String(c.id) === rid)) {
                conversations.value.push(conv)
              }
              console.log('[unread] 通过 friendId 恢复房间:', entry.friendId, '→ roomId:', rid, 'unread:', entry.count)
            } catch {
              // 恢复失败，保留条目等待下次尝试
              console.warn('[unread] 恢复房间失败，保留条目:', unmatchedRoomId)
            }
          } else {
            console.log('[unread] 保留无 friendId 的未匹配条目:', unmatchedRoomId, '→', entry.count)
          }
        }
        // 恢复后重排序
        conversations.value = [...conversations.value].sort(sortByLastMessage)
      }

      console.log('[unread] 恢复后未读摘要:', conversations.value.filter(c => (c.unreadCount ?? 0) > 0).map(c => `${c.id}:${c.unreadCount}`))
      persistUnread()

      // 恢复之前选中的会话
      const savedRoomId = localStorage.getItem(ACTIVE_ROOM_KEY)
      if (savedRoomId && conversations.value.some(c => String(c.id) === savedRoomId)) {
        activeRoomId.value = savedRoomId
        await loadHistory(savedRoomId)
      } else {
        // savedRoomId 不存在或已失效，清除
        activeRoomId.value = null
        localStorage.removeItem(ACTIVE_ROOM_KEY)
      }
    } catch {
      conversations.value = []
    }
  }

  /**
   * 切换激活会话
   * 【为什么先清空消息再加载】如果不先清空，加载新会话历史消息的短暂间隙里
   * 用户会看到上一个会话的消息残留，造成内容错乱。
   */
  async function selectRoom(roomId: string) {
    activeRoomId.value = roomId
    messages.value = []
    await loadHistory(roomId)
  }

  /**
   * 加载历史消息
   * 【首次加载 vs 向上翻页】
   * - 首次加载（不带 lastMsgId）：以服务端历史为基准，但保留尚未持久化的本地实时消息
   * - 向上翻页（带 lastMsgId）：新批次在前，旧消息在后，持续追加到头部
   *
   * 【合并策略】首次加载时服务端和本地都有消息，需要去重：
   *  1. 优先按 msgId 精确匹配（服务端返回的唯一消息 ID）
   *  2. 其次按数据库 id 匹配
   *  3. 最后按 senderId+content+timestamp 复合键兜底（timestamp 格式可能不一致）
   *  ——三层匹配保证既不去重遗漏，也不重复显示。
   */
  async function loadHistory(roomId: string, lastMsgId?: string) {
    // 递增版本号，用于检测过期的请求
    const currentVersion = ++loadHistoryVersion
    loading.value = true

    try {
      const res = await getHistory(roomId, lastMsgId)

      // 检查是否是最新请求，如果不是则丢弃响应
      if (currentVersion !== loadHistoryVersion) {
        return
      }

      const history: ChatMessage[] = res.data.data.map(normalizeMessage)

      if (lastMsgId) {
        messages.value = [...history.reverse(), ...messages.value]
      } else {
        // 首次加载：以服务端历史为基准，保留可能尚未持久化的本地实时消息
        const serverMsgs = history.reverse()
        // 分别收集服务端消息的 msgId 和 id，用于去重匹配
        const serverMsgIds = new Set(
          serverMsgs.map(m => m.msgId).filter(Boolean).map(String)
        )
        const serverDbIds = new Set(
          serverMsgs.map(m => m.id).filter(Boolean).map(String)
        )
        const serverKeys = new Set(
          serverMsgs.map(m => `${m.senderId}_${m.content}_${m.timestamp ?? m.createdAt}`)
        )
        const localOnlyMsgs = messages.value.filter(m => {
          // 优先按 msgId 精确匹配
          if (m.msgId && serverMsgIds.has(String(m.msgId))) return false
          // 再按数据库 id 匹配
          if (m.id && serverDbIds.has(String(m.id))) return false
          // 最后按复合键兜底（timestamp 格式可能不一致，仅作辅助）
          const key = `${m.senderId}_${m.content}_${m.timestamp ?? m.createdAt}`
          return !serverKeys.has(key)
        })
        messages.value = [...serverMsgs, ...localOnlyMsgs]
      }

      // 加载完成后：为所有有 replyTo 但无 snapshot 的消息，从已加载列表中查找补全
      backfillReplySnapshots()
    } finally {
      // 只有最新请求才更新 loading 状态
      if (currentVersion === loadHistoryVersion) {
        loading.value = false
      }
    }
  }

  /**
   * 为已加载消息批量补全回复快照：当被引用消息存在于当前列表时即可填充，
   * 这样即便服务端未带回快照，引用块也能渲染出来。
   */
  function backfillReplySnapshots(): void {
    if (messages.value.length === 0) return
    const msgIndex = new Map<string, ChatMessage>()
    for (const m of messages.value) {
      const key = m.id ?? m.msgId
      if (key) msgIndex.set(String(key), m)
    }
    for (const msg of messages.value) {
      if (!msg.replyTo || msg.replyToSnapshot) continue
      const target = msgIndex.get(String(msg.replyTo))
      if (!target) continue
      msg.replyToSnapshot = {
        senderId: String(target.senderId),
        senderName: '',
        text: previewByMsgType(target),
      }
    }
  }

  /**
   * 添加会话到列表
   * 【触发时机】新建私聊（从联系人面板发起）、进入某个群聊
   * 【为什么缓存好友名称】私聊会话创建时，对方还在好友列表中，但未来可能被删除。
   *  提前将对方昵称/备注写入 localStorage，保证删除好友后聊天记录中仍能显示对方名称。
   */
  function addConversation(conv: Conversation, activate = true) {
    // 私聊会话：从好友列表缓存对方名称到 localStorage，供删除好友后恢复
    if (conv.roomType === 2 && conv.friendId && !conv.cachedName) {
      const friendStore = useFriendStore()
      const friend = friendStore.friends.find(f => f.friendId === conv.friendId)
      if (friend?.remark || friend?.nickname) {
        conv.cachedName = friend.remark || friend.nickname
        saveCachedName(conv.friendId, conv.cachedName)
      }
    }
    if (!conversations.value.some(c => String(c.id) === String(conv.id))) {
      conversations.value.unshift(conv)
    }
    if (activate) {
      activeRoomId.value = conv.id
    }
  }

  /**
   * 删除会话
   * 【为什么删除的是正在查看的会话时自动切换到第一个】不切换的话 UI 仍在展示已删除会话的
   * 消息区域，activeRoomId 指向不存在的 roomId，消息列表和输入框会处于异常状态。
   */
  function removeConversation(roomId: string) {
    conversations.value = conversations.value.filter(c => String(c.id) !== String(roomId))
    if (String(activeRoomId.value) === String(roomId)) {
      activeRoomId.value = conversations.value.length > 0 ? conversations.value[0].id : null
    }
  }

  /**
   * 添加实时消息
   * 【注意】此方法只负责追加到当前消息数组，不负责未读计数。
   * 未读计数由 incrementUnread 独立维护，以实现会话切换时的清零逻辑。
   */
  function addMessage(msg: ChatMessage) {
    messages.value.push(normalizeMessage(msg))
  }

  /**
   * 更新会话的最后消息并重排序
   * 【为什么只在找到会话时才重建数组】如果每次都无条件重建，未找到会话时会产生不必要的
   * 数组拷贝和视图更新。找到时才 sort 是性能优化。
   */
  function updateConversationLastMessage(roomId: string, content: string, time: number) {
    const rid = String(roomId)
    const idx = conversations.value.findIndex(c => String(c.id) === rid)
    if (idx !== -1) {
      const conv = conversations.value[idx]
      conv.lastMessage = content
      conv.lastMessageTime = time
    }
    // 仅在找到会话时才重排序，避免不必要的数组重建
    if (idx !== -1) {
      conversations.value = [...conversations.value].sort(sortByLastMessage)
    }
  }

  /** 更新消息发送状态 */
  function updateMessageStatus(msgId: string, status: 'sending' | 'sent') {
    const msg = messages.value.find(m => m.msgId === msgId)
    if (msg) {
      msg.status = status
    }
  }

  /**
   * 将未读计数持久化到 localStorage
   * 【核心策略】保留不属于当前会话列表的旧条目，防止因 API 分页截断或房间 ID 变更导致
   *  未读计数丢失。旧条目在下一次 fetchRooms 时会通过 friendId 恢复机制重新关联到会话。
   * 【为什么同时写入 friendId】unmatched 条目恢复时需要通过 friendId 调用 getOrCreatePrivateRoom
   *  重建会话对象。
   */
  function persistUnread(): void {
    const userStore = useUserStore()
    if (!userStore.userInfo) {
      console.warn('[unread] persist 跳过: userInfo 为空')
      return
    }
    const unreadKey = `${UNREAD_KEY_PREFIX}_${userStore.userInfo.userId}`

    // 先读取 localStorage 中已有的条目（兼容旧格式）
    let rawExisting: Record<string, unknown> = {}
    try {
      const raw = localStorage.getItem(unreadKey)
      if (raw) rawExisting = JSON.parse(raw)
    } catch { /* 忽略损坏数据 */ }

    // 收集当前会话列表中有未读的条目
    const currentIds = new Set(conversations.value.map(c => String(c.id)))
    const map: Record<string, UnreadEntry> = {}
    for (const c of conversations.value) {
      if (c.unreadCount && c.unreadCount > 0) {
        const entry: UnreadEntry = { count: c.unreadCount }
        if (c.friendId) entry.friendId = c.friendId
        map[String(c.id)] = entry
      }
    }
    // 保留不属于当前会话列表的旧条目
    for (const [key, rawVal] of Object.entries(rawExisting)) {
      if (!currentIds.has(key) && !(key in map)) {
        const parsed = parseUnreadEntry(rawVal)
        if (parsed.count > 0) map[key] = parsed
      }
    }

    localStorage.setItem(unreadKey, JSON.stringify(map))
    // 写入后立即验证
    const verification = localStorage.getItem(unreadKey)
    console.log('[unread] persist:', unreadKey, JSON.stringify(map),
      '| 验证:', verification === JSON.stringify(map) ? 'OK' : 'MISMATCH',
      '| 会话未读列表:', conversations.value.filter(c => (c.unreadCount ?? 0) > 0).map(c => ({ id: c.id, count: c.unreadCount, friendId: c.friendId })))
  }

  /**
   * 增加目标会话的未读计数
   * 【触发时机】WebSocket 收到新消息但当前激活会话不是该消息所属会话时
   * 【兜底策略】如果会话尚未添加到 conversations 列表（如 findOrCreateTargetRoomId 异步
   *  尚未返回），直接写 localStorage，等会话创建后再通过 fetchRooms 恢复。
   */
  function incrementUnread(roomId: string, friendId?: string): void {
    const rid = String(roomId)
    console.log('[diagnose] incrementUnread 入参: roomId=', roomId, 'friendId=', friendId,
      '| 会话列表 IDs=', conversations.value.map(c => ({ id: c.id, friendId: c.friendId })))
    const conv = conversations.value.find(c => String(c.id) === rid)
    console.log('[diagnose] incrementUnread 查找结果: rid=', rid, '找到=', !!conv,
      '| conv.unreadCount=', conv?.unreadCount)
    if (conv) {
      conv.unreadCount = (conv.unreadCount ?? 0) + 1
      console.log('[unread] increment:', rid, '→', conv.unreadCount,
        '| 总会话数:', conversations.value.length,
        '| 未读摘要:', conversations.value.filter(c => (c.unreadCount ?? 0) > 0).map(c => `${c.id}:${c.unreadCount}`))
      persistUnread()
    } else {
      // 会话可能还未添加到列表（如 findOrCreateTargetRoomId 还没返回），直接写 localStorage
      console.warn('[unread] 未找到会话，直接写入 localStorage:', rid, 'friendId:', friendId)
      const userStore = useUserStore()
      if (userStore.userInfo) {
        const unreadKey = `${UNREAD_KEY_PREFIX}_${userStore.userInfo.userId}`
        let rawMap: Record<string, unknown> = {}
        try {
          const raw = localStorage.getItem(unreadKey)
          if (raw) rawMap = JSON.parse(raw)
        } catch { /* 忽略 */ }
        const entries: Record<string, UnreadEntry> = {}
        for (const [k, v] of Object.entries(rawMap)) {
          entries[k] = parseUnreadEntry(v)
        }
        const existing = entries[rid]
        const entry: UnreadEntry = {
          count: (existing?.count ?? 0) + 1,
          friendId: friendId ?? existing?.friendId,
        }
        entries[rid] = entry
        localStorage.setItem(unreadKey, JSON.stringify(entries))
        console.log('[unread] persist fallback:', unreadKey, rid, JSON.stringify(entry))
      }
    }
  }

  /** 清零目标会话的未读计数，并通知后端更新已读位置 */
  function clearUnread(roomId: string): void {
    const rid = String(roomId)
    const conv = conversations.value.find(c => String(c.id) === rid)
    if (conv) {
      conv.unreadCount = 0
      persistUnread()
      // 通知后端：用当前房间最新消息的 ID 作为已读位置
      const lastMsg = messages.value[messages.value.length - 1]
      const lastMsgId = lastMsg?.id ?? lastMsg?.msgId
      if (lastMsgId) {
        markRoomAsRead(rid, String(lastMsgId)).catch(() => {})
      }
    }
  }

  /**
   * 置顶/取消置顶会话
   * 【为什么按用户隔离持久化】不同账号登录同一浏览器时，置顶状态不应混淆。
   *  localStorage key 包含 userId，切换账号后置顶列表独立。
   */
  function togglePin(roomId: string): void {
    const rid = String(roomId)
    const conv = conversations.value.find(c => String(c.id) === rid)
    if (conv) {
      conv.pinned = !conv.pinned
      // 持久化置顶状态到 localStorage（按用户隔离存储）
      const userStore = useUserStore()
      const pinnedKey = `${PINNED_ROOMS_KEY_PREFIX}_${userStore.userInfo!.userId}`
      const pinnedIds = conversations.value
        .filter(c => c.pinned)
        .map(c => String(c.id))
      localStorage.setItem(pinnedKey, JSON.stringify(pinnedIds))
      conversations.value = [...conversations.value].sort(sortByLastMessage)
    }
  }

  function getActiveConversation(): Conversation | undefined {
    return conversations.value.find(c => String(c.id) === String(activeRoomId.value))
  }

  function $reset(): void {
    conversations.value = []
    activeRoomId.value = null
    messages.value = []
    loading.value = false
    localStorage.removeItem(ACTIVE_ROOM_KEY)
    // 不清除置顶和未读状态：localStorage key 已包含 userId，不同账号互不干扰
  }

  return {
    conversations,
    activeRoomId,
    messages,
    loading,
    fetchRooms,
    selectRoom,
    loadHistory,
    addConversation,
    removeConversation,
    addMessage,
    updateConversationLastMessage,
    updateMessageStatus,
    incrementUnread,
    clearUnread,
    togglePin,
    getActiveConversation,
    $reset,
  }
})

/**
 * 将服务端 ChatRoom 实体转换为前端 Conversation 视图对象
 * 【为什么需要转换】服务端 ChatRoom 是数据库映射实体，Conversation 是前端视图层聚合对象，
 * 包含 unreadCount、pinned、friendId 等纯前端状态字段。两者职责不同，需要做一次映射。
 *
 * 【私聊对方 ID 解析策略】私聊房间名格式为 "private_{minId}_{maxId}"，
 * 通过比对当前 userId 确定哪一半是对方 ID。
 *
 * 【显示名称优先级】好友列表（remark/昵称） > 后端查 im_user 表（friendName） > localStorage 缓存
 * 好友列表中的备注和昵称是用户自己设置的，优先级最高；
 * 后端查表结果次之（与好友关系无关，删除好友后仍能查到）；
 * localStorage 缓存作为最后的兜底。
 */
function roomToConversation(room: ChatRoom, currentUserId: string): Conversation {
  const conv: Conversation = {
    id: String(room.id),
    name: room.name,
    roomType: room.roomType,
    creatorId: String(room.creatorId),
    memberCount: room.memberCount,
    avatar: room.avatar || '',
    announcement: room.announcement || '',
    status: room.status,
    lastMessage: room.lastMessage || '',
    lastMessageTime: room.lastMessageTime
      ? new Date(room.lastMessageTime).getTime()
      : undefined,
    unreadCount: room.unreadCount ?? 0,
    pinned: false,
  }
  // 私聊房间名格式为 "private_{minId}_{maxId}"，据此解析对方的用户 ID
  if (room.roomType === 2) {
    const match = room.name.match(/^private_(\d+)_(\d+)$/)
    if (match) {
      const idA = match[1]
      const idB = match[2]
      conv.friendId = String(idA) === String(currentUserId) ? idB : idA
      // 显示名称优先级：好友列表 > 后端查 im_user 表 > localStorage 缓存
      const friendStore = useFriendStore()
      const friend = friendStore.friends.find(f => f.friendId === conv.friendId)
      if (friend?.remark || friend?.nickname) {
        conv.cachedName = friend.remark || friend.nickname
        saveCachedName(conv.friendId!, conv.cachedName)
      } else if (room.friendName) {
        // 后端从 im_user 表查询的昵称，与好友关系无关
        conv.cachedName = room.friendName
        saveCachedName(conv.friendId!, room.friendName)
      } else {
        const cached = loadCachedName(conv.friendId!)
        if (cached) conv.cachedName = cached
      }
    }
  }
  return conv
}

/**
 * 会话排序规则：置顶会话优先，然后按 lastMessageTime 降序
 * 【为什么是降序而非升序】IM 会话列表的标准 UI 模式是最近聊过的在最上面，
 * 与国际主流 IM 产品（微信、WhatsApp 等）的交互习惯一致。
 * 【为什么置顶独立于时间排序】置顶是一种用户主动行为，优先级高于时间维度。
 * 如果置顶和不置顶混排，用户找不到自己固定置顶的会话，置顶功能就失去了意义。
 */
function sortByLastMessage(a: Conversation, b: Conversation): number {
  if (a.pinned && !b.pinned) return -1
  if (!a.pinned && b.pinned) return 1
  const timeA = a.lastMessageTime ?? 0
  const timeB = b.lastMessageTime ?? 0
  return timeB - timeA
}

/** 根据 msgType 生成快照预览文本（与 Chat.vue 中的 formatMessagePreview 保持一致） */
function previewByMsgType(msg: ChatMessage): string {
  switch (msg.msgType) {
    case 1: return '[图片]'
    case 2: {
      try { return `[文件] ${JSON.parse(msg.content).fileName ?? ''}` } catch { return '[文件]' }
    }
    case 3: return '[语音消息]'
    case 4: return '[视频]'
    default: return msg.content
  }
}
