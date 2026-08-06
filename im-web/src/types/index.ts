/**
 * API 统一响应包装
 * 后端若依框架所有接口统一返回此格式，code=200 表示成功。
 */
export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

/**
 * 当前登录用户的身份信息
 *
 * 【token 为什么放在 UserInfo 里】
 * 登录接口同时返回用户信息 + JWT token，放在一个对象中便于一次性存入 Store。
 *
 * 【sessionId 为什么是可选的】
 * 只有 WebSocket 连接建立后后端才会分配 sessionId，登录时尚未建立连接。
 *
 * 【phone / bio / email / gender / birthday 为什么是可选的】
 * 注册时只要求 username + password + nickname，其余字段后续可选补充。
 */
export interface UserInfo {
  token: string
  userId: string
  sessionId?: string
  username: string
  nickname: string
  avatar: string
  phone?: string
  bio?: string
  email?: string
  gender?: number
  birthday?: string
  lastSeenAt?: string
}

/**
 * 其他用户的公开资料（查看他人资料卡时使用）
 *
 * 【与 UserInfo 的区别】
 * UserInfo 包含 token 和 sessionId 等认证信息，用于当前登录用户；
 * UserProfile 包含在线状态、好友关系、共同群聊数等"他人视角"的信息，
 * 用于展示资料卡和判断可执行的操作（加好友、发消息等）。
 *
 * 【isFriend vs canAddFriend vs canSendMessage】
 * 三个字段独立判断，而不是用一个 status 枚举统管：
 * - isFriend：已是好友，展示"发消息"入口
 * - canAddFriend：非好友但可添加（未被拉黑、隐私设置允许）
 * - canSendMessage：群聊非好友也可发消息，控制私聊消息权限
 *
 * 【friendRequestStatus】
 * 0=未发送过请求, 1=已发送待处理, 2=被拒绝
 * 前端据此决定显示"添加好友""等待验证""已拒绝"等按钮文案和交互。
 */
export interface UserProfile {
  userId: string
  username: string
  nickname: string
  avatar: string
  bio: string
  phone: string | null
  online: boolean
  lastSeenAt: string | null
  commonGroupCount: number
  isFriend: boolean
  canAddFriend: boolean
  canSendMessage: boolean
  friendRequestStatus: number
  email?: string
  gender?: number
  birthday?: string
}

/**
 * 共同群聊（查看他人资料卡时展示的共同群组列表）
 * 仅包含基本展示字段，与 ChatRoom 完整实体区分。
 */
export interface CommonGroup {
  id: string
  name: string
  avatar: string
  memberCount: number
}

/** 聊天室（服务端数据实体，对应数据库 im_room 表） */
export interface ChatRoom {
  id: string
  name: string
  /** 房间类型：1=群聊, 2=私聊 */
  roomType: number
  creatorId: string
  memberCount: number
  avatar: string
  maxMembers: number
  announcement: string
  /** 房间状态：0=正常, 1=已解散/禁用 */
  status: number
  createdAt: string
  /** 最后一条消息内容摘要 */
  lastMessage?: string
  /** 最后一条消息时间 */
  lastMessageTime?: string
  /** 私聊房间中对方的昵称（后端从 im_user 表查询，与好友关系无关） */
  friendName?: string
  /** 当前用户在该房间的未读消息数（后端查询时填充） */
  unreadCount?: number
}

/**
 * 聊天消息（核心数据实体）
 *
 * 【id vs msgId】
 * - id：数据库自增主键，用于服务端分页查询
 * - msgId：UUID，前端生成的消息唯一标识，用于前端乐观更新和发送状态追踪
 * 两者分离：前端发送消息时 msgId 即存在但 id 尚未分配（需等服务端持久化后返回），
 * 解决了"发送中"状态下前端需要引用消息但数据库 ID 还不存在的问题。
 *
 * 【status 前端本地状态】
 * 非服务端字段，仅在前端使用：
 * - sending：消息已提交到 WebSocket 但尚未收到 ACK
 * - sent：收到服务端 ACK 确认
 * 用于在消息气泡旁显示发送中/已发送的指示器。
 *
 * 【chatType】
 * 1=私聊, 2=群聊，决定消息如何路由（精准推送给单用户 vs 广播给群成员）。
 *
 * 【msgType】
 * 0=文本, 1=图片, 2=文件, 3=语音, 4=视频
 * 前端根据此值渲染不同的消息气泡样式（文本气泡 vs 图片缩略图 vs 语音播放条）。
 *
 * 【editedAt】
 * null 表示未编辑。非 null 时前端在消息旁展示"已编辑"标签。
 *
 * 【forwarded / forwardFrom】
 * 是否为转发的消息及其来源。转发消息的气泡样式与普通消息不同（缩进 + 来源标注）。
 */
export interface ChatMessage {
  id?: string
  msgId?: string
  senderId: string
  receiverId: string
  chatType: number
  msgType: number
  content: string
  timestamp?: number
  createdAt?: string
  /** 最后编辑时间，null 表示未编辑 */
  editedAt?: string | null
  /** 是否为转发的消息 */
  forwarded?: boolean
  /** 转发来源发送者名称 */
  forwardFrom?: string
  /** 前端本地状态: sending=发送中, sent=已发送 */
  status?: 'sending' | 'sent'
  /** 回复引用：被引用消息的 ID */
  replyTo?: string
  /**
   * 回复引用的元数据快照：被引用消息的发送者 ID、显示名称和预览文本。
   * 服务端在响应历史消息或转发实时消息时填充，前端发送新消息时也会填入本地副本，
   * 避免因被引用消息不在已加载分页内导致引用块消失。
   */
  replyToSnapshot?: {
    senderId: string
    senderName: string
    text: string
  }
}

/**
 * WebSocket 消息协议（前后端通信统一格式）
 *
 * 【消息类型含义】
 * - CHAT：聊天消息（单聊/群聊文本及多媒体）
 * - ACK：服务端确认消息已收到并持久化（前端据此更新消息状态为 sent）
 * - SYSTEM：系统通知（被踢出群、群解散等）
 * - HEARTBEAT：心跳 PING/PONG
 * - SYNC：离线消息同步（用户上线后服务端批量推送离线期间的消息）
 * - FRIEND_REQUEST / FRIEND_ACCEPTED：好友请求/接受通知（实时推送，无需轮询）
 * - GROUP_NOTIFY：群组变更通知（新成员加入、退出等）
 * - MEMBER_ROLE_CHANGE：群成员角色变更
 * - MEMBER_MUTE_CHANGE：群成员禁言状态变更
 * - USER_ONLINE / USER_OFFLINE：用户上下线通知（驱动好友列表在线状态徽标）
 * - TYPING：正在输入提示
 * - RECALL：消息撤回
 * - CALL_OFFER / CALL_ANSWER / CALL_REJECT / CALL_ICE / CALL_HANGUP：WebRTC 音视频通话信令
 * - MESSAGE_EDIT：消息编辑（已发送消息被编辑后的更新推送）
 * - MESSAGE_PIN：消息置顶
 * - USER_PROFILE_UPDATED：用户资料变更广播（联动更新好友列表中的昵称/头像）
 *
 * 【data 字段类型】
 * 不同 type 对应不同的 data 结构，使用 unknown 类型以保持灵活性，
 * 各消息处理器根据 type 自行做类型断言。
 */
export interface WSMessage {
  type: 'CHAT' | 'ACK' | 'SYSTEM' | 'HEARTBEAT' | 'SYNC' | 'FRIEND_REQUEST' | 'FRIEND_ACCEPTED' | 'GROUP_NOTIFY' | 'MEMBER_ROLE_CHANGE' | 'MEMBER_MUTE_CHANGE' | 'USER_ONLINE' | 'USER_OFFLINE' | 'TYPING' | 'RECALL' | 'CALL_OFFER' | 'CALL_ANSWER' | 'CALL_REJECT' | 'CALL_ICE' | 'CALL_HANGUP' | 'MESSAGE_EDIT' | 'MESSAGE_PIN' | 'USER_PROFILE_UPDATED'
  data: unknown
  timestamp: number
}

/** 登录请求 */
export interface LoginRequest {
  username: string
  password: string
}

/** 注册请求 */
export interface RegisterRequest {
  username: string
  password: string
  nickname: string
}

/**
 * 好友请求（待处理的添加好友申请）
 * fromUserId/fromNickname/fromAvatar：发起请求方的信息，供被请求方展示
 * message：发起请求时的附言（验证消息）
 */
export interface FriendRequest {
  id: string
  fromUserId: string
  fromNickname: string
  fromAvatar: string
  message: string
  createdAt: string
}

/**
 * 好友信息
 * 【remark vs nickname】
 * remark：当前用户给该好友设置的备注名（仅自己可见）
 * nickname：好友自己设置的昵称
 * 显示优先级：remark > nickname（如果设置了备注，优先显示备注）
 */
export interface FriendInfo {
  friendId: string
  nickname: string
  avatar: string
  remark: string
  online: boolean
  bio?: string
  lastSeenAt?: string
}

/** 群组成员 */
export interface GroupMember {
  userId: string
  nickname: string
  avatar: string
  /** 角色：0=普通成员, 1=管理员, 2=群主 */
  role: number
  /** 是否被禁言 */
  muted?: boolean
  joinedAt: string
}

/**
 * 会话（前端统一的房间/私聊/群聊视图对象）
 *
 * 【为什么需要 Conversation 而不是直接用 ChatRoom】
 * ChatRoom 是服务端数据实体，只包含数据库字段；
 * Conversation 是前端视图层聚合对象，增加了：
 * - friendId / cachedName：私聊的对方信息
 * - unreadCount / pinned：纯前端状态（localStorage 持久化）
 * - lastMessage / lastMessageTime：会话摘要（服务端聚合）
 *
 * 【unreadCount 为什么是前端本地追踪而非服务端字段】
 * 未读数的判断依据是"消息到达时当前激活会话是否为目标会话"，
 * 这个判断逻辑依赖前端 UI 状态，服务端无法得知。
 * 因此未读计数在前端通过 incrementUnread / clearUnread 维护。
 *
 * 【pinned 为什么是前端本地状态】
 * 置顶是用户个人的 UI 偏好，不需要同步到服务端。
 * 通过 localStorage 按 userId 隔离持久化。
 */
export interface Conversation {
  id: string
  name: string
  roomType: number
  creatorId: string
  memberCount: number
  avatar: string
  announcement: string
  status: number
  /** 私聊时存储对方的用户 ID，用于消息路由 */
  friendId?: string
  /** 私聊时缓存对方显示名称，删除好友后仍然保留 */
  cachedName?: string
  lastMessage?: string
  lastMessageTime?: number
  /** 未读消息数（前端本地追踪） */
  unreadCount?: number
  /** 是否置顶（前端本地状态） */
  pinned?: boolean
  /** 群聊最大成员数 */
  maxMembers?: number
  /** 创建时间 */
  createdAt?: string
}

/**
 * 多媒体消息内容
 * msgType !== 0 时，ChatMessage.content 为此结构的 JSON 字符串。
 * 【为什么用 JSON 字符串而非独立字段】
 * 文本消息和多媒体的字段差异大（文本只有一段文字，图片有 url+尺寸，语音有时长），
 * 如果都放在顶层会导致大量可选字段。通过 JSON 字符串存储多媒体元数据，
 * 顶层保持简洁，按需解析，新增多媒体类型无需改表结构。
 */
export interface MediaContent {
  url: string
  fileName: string
  fileSize: number
  /** 语音消息专用：时长（秒） */
  duration?: number
}

/** 文件上传响应 */
export interface FileUploadResult {
  url: string
  fileName: string
  fileSize: number
}

/**
 * 隐私设置（对应隐私设置面板）
 * 字段值含义：
 * - whoCanAddMe：0=所有人, 1=需要验证, 2=不允许
 * - whoCanSeePhone / whoCanSeeLastSeen：0=所有人, 1=好友, 2=仅自己
 * 使用数字而非枚举是为了与后端 Java 枚举的 ordinal 值直接对应，减少序列化转换。
 */
export interface PrivacySettings {
  whoCanAddMe: number
  whoCanSeePhone: number
  whoCanSeeLastSeen: number
}

/**
 * 通知偏好设置
 * 0=关闭, 1=开启
 */
export interface NotifySettings {
  notifySound: number
  notifyPreview: number
  notifyDesktop: number
  notifyCall: number
}

/**
 * 群权限配置（按角色分配权限模板）
 * role：角色标识，0=普通成员权限模板, 1=管理员权限模板, 2=群主权限模板
 * 各字段：0=禁止, 1=允许
 */
export interface GroupPermission {
  role: number
  sendMedia: number
  sendSticker: number
  mentionAll: number
  pinMessage: number
  changeInfo: number
  inviteUser: number
  kickUser: number
  muteUser: number
}

/**
 * 右侧面板类型
 * 主界面右侧面板根据用户操作切换不同内容：
 * - Profile：个人资料卡
 * - Settings：设置中心
 * - EditProfile：编辑个人资料
 * - PrivacySettings / NotificationSettings：隐私和通知偏好
 * - UserProfile：查看他人资料卡
 * - GroupPermission：群权限配置
 * - Sessions：多设备会话管理
 */
export type PanelType = 'Profile' | 'Settings' | 'EditProfile' | 'PrivacySettings' | 'NotificationSettings' | 'UserProfile' | 'GroupPermission' | 'Sessions'

/**
 * 面板打开指令
 * props 携带面板所需的参数，如 UserProfile 面板需要目标 userId。
 * 使用 Record<string, unknown> 而非具体类型是因为不同面板的参数差异大，
 * 用泛型约束反而增加维护成本。
 */
export interface PanelEntry {
  type: PanelType
  props?: Record<string, unknown>
}

/** 邀请链接（群聊邀请功能） */
export interface InviteLink {
  id: string
  roomId: string
  creatorId: string
  token: string
  name: string | null
  expireAt: string | null
  maxUses: number | null
  usedCount: number
  revoked: boolean | null
  expired: boolean | null
  createdAt: string
}

/** 邀请链接详情（后端查询接口返回） */
export interface InviteLinkInfo {
  token: string
  name: string | null
  expireAt: string | null
  expired: boolean
  revoked: boolean
  maxUses: number | null
  usedCount: number
  roomId: string
  groupName: string
  memberCount: number
  groupAvatar: string
  isMember: boolean
}

/**
 * 设备会话（多端登录管理）
 * isCurrent：标记当前浏览器是否为此会话设备
 * isOnline：此设备当前是否保持 WebSocket 连接
 * 两者不同：isCurrent 是设备身份标记（不变），isOnline 是连接状态（动态变化）。
 */
export interface UserSession {
  id: string
  userId: string
  deviceInfo: string
  ipAddress: string
  loginAt: string
  lastActive: string
  /** 是否为当前设备会话 */
  isCurrent: boolean
  /** 当前会话是否在线（WebSocket 已连接） */
  isOnline: boolean
}

/**
 * 全局搜索结果（跨实体搜索）
 * 【为什么三类结果放在一个接口中】全局搜索框输入关键词后统一请求，
 * 一次返回联系人、群组、消息三类结果，减少请求次数，提升搜索响应速度。
 */
export interface GlobalSearchResult {
  contacts: UserInfo[]
  groups: ChatRoom[]
  messages: ChatMessage[]
}
