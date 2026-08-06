<template>
  <transition name="call-fade">
    <div v-if="callState !== 'idle'" class="call-overlay" @click.self="handleCancel">
      <div class="call-dialog">
        <!-- 来电 / 呼出 通用头像 -->
        <div class="call-avatar" :style="{ background: avatarColor }">
          {{ initial }}
        </div>
        <div class="call-name">{{ peerName }}</div>
        <div class="call-status">
          <template v-if="callState === 'calling'">正在呼叫...</template>
          <template v-else-if="callState === 'ringing'">来电响铃中...</template>
          <template v-else-if="callState === 'connecting'">连接中...</template>
          <template v-else-if="callState === 'connected'">{{ callType === 'video' ? '视频通话中' : '语音通话中' }} {{ formattedDuration }}</template>
        </div>

        <!-- 视频/语音 远端画面 -->
        <video
          v-if="callType === 'video' && callState === 'connected'"
          ref="remoteVideoRef"
          class="remote-video"
          autoplay
          playsinline
        ></video>

        <!-- 本地小窗 -->
        <video
          v-if="callType === 'video' && callState === 'connected' && localStream"
          ref="localVideoRef"
          class="local-video"
          autoplay
          playsinline
          muted
        ></video>

        <!-- 操作按钮 -->
        <div class="call-actions">
          <!-- 挂断 -->
          <button class="call-btn hangup" @click="handleHangup">
            <svg width="28" height="28" viewBox="0 0 24 24" fill="white" transform="rotate(135)"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.12.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.58 2.81.7A2 2 0 0 1 22 16.92z"/></svg>
          </button>

          <!-- 来电：接听 -->
          <template v-if="callState === 'ringing'">
            <button v-if="callType === 'video'" class="call-btn accept" @click="handleAccept">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="white"><path d="M23 7l-7 5 7 5V7z"/><rect x="1" y="5" width="15" height="14" rx="2" ry="2" fill="white"/></svg>
            </button>
            <button v-else class="call-btn accept" @click="handleAccept">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="white"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.12.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.58 2.81.7A2 2 0 0 1 22 16.92z"/></svg>
            </button>
          </template>

          <!-- 通话中：静音/切换摄像头 -->
          <template v-if="callState === 'connected'">
            <button class="call-btn toggle" :class="{ active: isMuted }" @click="toggleMute">
              <svg v-if="!isMuted" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="2"><path d="M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2"/><line x1="12" y1="19" x2="12" y2="23"/></svg>
              <svg v-else width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="2"><line x1="1" y1="1" x2="23" y2="23"/><path d="M9 9v3a3 3 0 0 0 5.12 2.12M15 9.34V4a3 3 0 0 0-5.94-.6"/></svg>
            </button>
            <button v-if="callType === 'video'" class="call-btn toggle" @click="toggleCamera">
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="2"><path d="M23 7l-7 5 7 5V7z"/><rect x="1" y="5" width="15" height="14" rx="2" ry="2"/></svg>
            </button>
          </template>
        </div>
      </div>
    </div>
  </transition>
</template>

<script setup lang="ts">
import { ref, computed, onUnmounted, watch } from 'vue'

type CallState = 'idle' | 'calling' | 'ringing' | 'connecting' | 'connected'
type CallType = 'audio' | 'video'

export interface CallEndInfo {
  callType: CallType
  peerId: string
  peerName: string
  duration: number
  state: CallState
}

const emit = defineEmits<{
  callEnd: [info: CallEndInfo]
}>()

const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#6EC9CB','#FAA774','#7BC862']

const callState = ref<CallState>('idle')
const callType = ref<CallType>('audio')
const peerName = ref('')
const peerId = ref('')
const avatarColor = ref(AVATAR_COLORS[0])
const initial = ref('?')

const isMuted = ref(false)
const callDuration = ref(0)
let durationTimer: ReturnType<typeof setInterval> | null = null

const localStream = ref<MediaStream | null>(null)
const remoteVideoRef = ref<HTMLVideoElement>()
const localVideoRef = ref<HTMLVideoElement>()

let peerConnection: RTCPeerConnection | null = null

const ICE_SERVERS: RTCConfiguration = {
  iceServers: [{ urls: 'stun:stun.l.google.com:19302' }]
}

const formattedDuration = computed(() => {
  const min = Math.floor(callDuration.value / 60)
  const sec = callDuration.value % 60
  return `${min}:${sec.toString().padStart(2, '0')}`
})

/** 发起通话 */
async function startCall(type: CallType, targetId: string, targetName: string, sendSignal: (data: unknown) => void): Promise<void> {
  callType.value = type
  peerId.value = targetId
  peerName.value = targetName
  avatarColor.value = AVATAR_COLORS[Math.abs(parseInt(targetId, 10) || 0) % AVATAR_COLORS.length]
  initial.value = targetName.charAt(0).toUpperCase()
  callState.value = 'calling'

  try {
    const constraints = type === 'video'
      ? { audio: true, video: { width: 640, height: 480 } }
      : { audio: true, video: false }
    localStream.value = await navigator.mediaDevices.getUserMedia(constraints)

    // 发送通话邀请信令
    sendSignal({
      type: 'CALL_OFFER',
      data: { callType: type, targetId },
      timestamp: Date.now(),
    })
  } catch {
    callState.value = 'idle'
    localStream.value = null
  }
}

/** 收到来电 */
function handleIncomingCall(fromId: string, fromName: string, type: CallType): void {
  callType.value = type
  peerId.value = fromId
  peerName.value = fromName
  avatarColor.value = AVATAR_COLORS[Math.abs(parseInt(fromId, 10) || 0) % AVATAR_COLORS.length]
  initial.value = fromName.charAt(0).toUpperCase()
  callState.value = 'ringing'
  playRingtone()
}

/** 接听 */
async function handleAccept(): Promise<void> {
  callState.value = 'connecting'
  stopRingtone()
}

/** 拒绝/取消 */
function handleCancel(): void {
  emitCallEnd()
  reset()
}

/** 挂断 */
function handleHangup(): void {
  emitCallEnd()
  if (peerConnection) {
    peerConnection.close()
    peerConnection = null
  }
  reset()
}

/** 通话结束时发出事件，携带通话信息 */
function emitCallEnd(): void {
  const state = callState.value
  if (state === 'idle') return
  emit('callEnd', {
    callType: callType.value,
    peerId: peerId.value,
    peerName: peerName.value,
    duration: callDuration.value,
    state,
  })
}

function reset(): void {
  stopRingtone()

  // 停止本地媒体流的所有轨道
  if (localStream.value) {
    localStream.value.getTracks().forEach(t => t.stop())
    localStream.value = null
  }

  // 关闭 RTCPeerConnection，释放网络资源
  if (peerConnection) {
    peerConnection.close()
    peerConnection = null
  }

  // 清理定时器
  if (durationTimer) {
    clearInterval(durationTimer)
    durationTimer = null
  }

  callState.value = 'idle'
  callDuration.value = 0
  isMuted.value = false
}

/** 建立WebRTC连接（在信令交换SDP后调用） */
async function establishConnection(sdp: RTCSessionDescriptionInit, sendSignal: (data: unknown) => void): Promise<void> {
  peerConnection = new RTCPeerConnection(ICE_SERVERS)

  if (localStream.value) {
    localStream.value.getTracks().forEach(track => {
      peerConnection!.addTrack(track, localStream.value!)
    })
  }

  peerConnection.ontrack = (event) => {
    if (remoteVideoRef.value && event.streams[0]) {
      remoteVideoRef.value.srcObject = event.streams[0]
    }
  }

  peerConnection.onicecandidate = (event) => {
    if (event.candidate) {
      sendSignal({
        type: 'CALL_ICE',
        data: { candidate: event.candidate.toJSON(), targetId: peerId.value },
        timestamp: Date.now(),
      })
    }
  }

  await peerConnection.setRemoteDescription(sdp)

  if (localVideoRef.value && localStream.value) {
    localVideoRef.value.srcObject = localStream.value
  }

  callState.value = 'connected'
  callDuration.value = 0
  durationTimer = setInterval(() => { callDuration.value++ }, 1000)
}

function toggleMute(): void {
  if (localStream.value) {
    localStream.value.getAudioTracks().forEach(t => { t.enabled = !t.enabled })
    isMuted.value = !isMuted.value
  }
}

function toggleCamera(): void {
  if (localStream.value) {
    localStream.value.getVideoTracks().forEach(t => { t.enabled = !t.enabled })
  }
}

// 简易铃声（使用 AudioContext 合成）
let ringtoneCtx: AudioContext | null = null
let ringtoneOsc: OscillatorNode | null = null

function playRingtone(): void {
  try {
    ringtoneCtx = new AudioContext()
    ringtoneOsc = ringtoneCtx.createOscillator()
    const gain = ringtoneCtx.createGain()
    ringtoneOsc.connect(gain)
    gain.connect(ringtoneCtx.destination)
    ringtoneOsc.frequency.value = 440
    ringtoneOsc.type = 'sine'
    gain.gain.value = 0.1
    ringtoneOsc.start()
  } catch { /* 忽略 */ }
}

function stopRingtone(): void {
  try {
    ringtoneOsc?.stop()
    ringtoneCtx?.close()
  } catch { /* 忽略 */ }
  ringtoneOsc = null
  ringtoneCtx = null
}

onUnmounted(() => { reset() })

defineExpose({
  startCall,
  handleIncomingCall,
  handleAccept,
  handleHangup,
  handleCancel,
  establishConnection,
  callState,
  peerId,
})
</script>

<style scoped>
.call-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.7);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
  backdrop-filter: blur(4px);
}

.call-fade-enter-active,
.call-fade-leave-active { transition: opacity 0.3s ease; }
.call-fade-enter-from,
.call-fade-leave-to { opacity: 0; }

.call-dialog {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 40px 48px;
  background: linear-gradient(135deg, #1a1a2e, #16213e);
  border-radius: 24px;
  min-width: 340px;
  position: relative;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.5);
}

.call-avatar {
  width: 96px;
  height: 96px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 36px;
  font-weight: 600;
  animation: avatarPulse 2s ease-in-out infinite;
}

@keyframes avatarPulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(42, 171, 238, 0.4); }
  50% { box-shadow: 0 0 0 20px rgba(42, 171, 238, 0); }
}

.call-name {
  font-size: 22px;
  font-weight: 600;
  color: #fff;
}

.call-status {
  font-size: 14px;
  color: rgba(255, 255, 255, 0.6);
}

.remote-video {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 24px;
  z-index: -1;
}

.local-video {
  position: absolute;
  bottom: 100px;
  right: 16px;
  width: 140px;
  height: 105px;
  border-radius: 12px;
  object-fit: cover;
  border: 2px solid rgba(255, 255, 255, 0.3);
  z-index: 1;
}

.call-actions {
  display: flex;
  gap: 20px;
  margin-top: 12px;
}

.call-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  border-radius: 50%;
  border: none;
  cursor: pointer;
  transition: all 0.2s;
}

.call-btn.hangup {
  background: var(--text-danger);
}
.call-btn.hangup:hover {
  background: #e04848;
  transform: scale(1.1);
}

.call-btn.accept {
  background: #4DCD5E;
  animation: acceptPulse 1.5s ease-in-out infinite;
}
.call-btn.accept:hover {
  background: #3ab84c;
  transform: scale(1.1);
}

@keyframes acceptPulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(77, 205, 94, 0.5); }
  50% { box-shadow: 0 0 0 15px rgba(77, 205, 94, 0); }
}

.call-btn.toggle {
  background: rgba(255, 255, 255, 0.15);
}
.call-btn.toggle:hover {
  background: rgba(255, 255, 255, 0.25);
}
.call-btn.toggle.active {
  background: rgba(255, 255, 255, 0.4);
}
</style>
