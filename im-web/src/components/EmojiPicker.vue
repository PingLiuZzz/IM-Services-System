<template>
  <div v-if="visible" class="emoji-picker" @click.stop>
    <!-- 搜索框 -->
    <div class="ep-search-wrap">
      <input v-model="query" class="ep-search" placeholder="搜索表情..." />
    </div>
    <!-- 分类标签 -->
    <div class="ep-tabs">
      <button
        v-for="(cat, idx) in categories"
        :key="cat.name"
        :class="['ep-tab', { active: activeTab === idx }]"
        @click="activeTab = idx"
        :title="cat.label"
      >{{ cat.icon }}</button>
    </div>
    <!-- 表情网格 -->
    <div class="ep-grid-wrap">
      <div v-if="filteredEmojis.length === 0" class="ep-empty">无匹配表情</div>
      <div v-else class="ep-grid">
        <button
          v-for="(emoji, idx) in filteredEmojis"
          :key="idx"
          class="ep-emoji"
          @click="onSelect(emoji)"
        >{{ emoji }}</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'

const props = defineProps<{ visible: boolean }>()
const emit = defineEmits<{
  select: [emoji: string]
  close: []
}>()

const query = ref('')
const activeTab = ref(0)

// 每次重新打开表情面板时，重置搜索词与分类，避免上次的搜索条件残留
watch(() => props.visible, (val) => {
  if (val) {
    query.value = ''
    activeTab.value = 0
  }
})

interface EmojiCategory {
  name: string
  label: string
  icon: string
  emojis: string[]
}

const categories: EmojiCategory[] = [
  {
    name: 'smileys', label: '表情', icon: '😀',
    emojis: ['😀','😃','😄','😁','😆','😅','🤣','😂','🙂','😉','😊','😇','🥰','😍','🤩','😘','😗','😚','😙','🥲','😋','😛','😜','🤪','😝','🤑','🤗','🤭','🤫','🤔','🫡','🤐','🤨','😐','😑','😶','🫥','😏','😒','🙄','😬','🤥','😌','😔','😪','🤤','😴','😷','🤒','🤕','🤢','🤮','🥵','🥶','🥴','😵','🤯','🤠','🥳','🥸','😎','🤓','🧐','😕','🫤','😟','🙁','😮','😯','😲','😳','🥺','🥹','😦','😧','😨','😰','😥','😢','😭','😱','😖','😣','😞','😓','😩','😫','🥱','😤','😡','😠','🤬','😈','👿','💀','☠️','💩','🤡','👹','👺','👻','👽','👾','🤖']
  },
  {
    name: 'gestures', label: '手势', icon: '👋',
    emojis: ['👋','🤚','🖐️','✋','🖖','🫱','🫲','🫳','🫴','👌','🤌','🤏','✌️','🤞','🫰','🤟','🤘','🤙','👈','👉','👆','🖕','👇','☝️','🫵','👍','👎','✊','👊','🤛','🤜','👏','🙌','🫶','👐','🤲','🤝','🙏','✍️','💅','🤳','💪','🦾','🦿','🦵','🦶','👂','🦻','👃','🧠','🫀','🫁','🦷','🦴','👀','👁️','👅','👄']
  },
  {
    name: 'animals', label: '动物', icon: '🐶',
    emojis: ['🐶','🐱','🐭','🐹','🐰','🦊','🐻','🐼','🐻‍❄️','🐨','🐯','🦁','🐮','🐷','🐽','🐸','🐵','🙈','🙉','🙊','🐒','🐔','🐧','🐦','🐤','🐣','🐥','🦆','🦅','🦉','🦇','🐺','🐗','🐴','🦄','🐝','🪱','🐛','🦋','🐌','🐞','🐜','🪰','🪲','🪳','🦟','🦗','🕷️','🦂','🐢','🐍','🦎','🦖','🦕','🐙','🦑','🦐','🦞','🦀','🐡','🐠','🐟','🐬','🐳','🐋','🦈','🐊','🐅','🐆','🦓','🦍','🦧','🐘','🦛','🦏','🐪','🐫','🦒','🦘','🦬','🐃','🐂','🐄','🐎','🐖','🐏','🐑','🦙','🐐','🦌','🐕','🐩','🦮']
  },
  {
    name: 'food', label: '食物', icon: '🍔',
    emojis: ['🍏','🍎','🍐','🍊','🍋','🍌','🍉','🍇','🍓','🫐','🍈','🍒','🍑','🥭','🍍','🥥','🥝','🍅','🍆','🥑','🫛','🥦','🥬','🥒','🌶️','🫑','🌽','🥕','🫒','🧄','🧅','🥔','🍠','🫘','🥐','🥯','🍞','🥖','🥨','🧀','🥚','🍳','🧈','🥞','🧇','🥓','🥩','🍗','🍖','🦴','🌭','🍔','🍟','🍕','🫓','🥪','🥙','🧆','🌮','🌯','🫔','🥗','🥘','🫕','🥫','🍝','🍜','🍲','🍛','🍣','🍱','🥟','🦪','🍤','🍙','🍚','🍘','🍥','🥠','🥮','🍢','🍡','🍧','🍨','🍦','🥧','🧁','🍰','🎂','🍮','🍭','🍬','🍫','🍿','🍩','🍪','🌰','🥜','🍯']
  },
  {
    name: 'activities', label: '活动', icon: '⚽',
    emojis: ['⚽','🏀','🏈','⚾','🥎','🎾','🏐','🏉','🥏','🎱','🪀','🏓','🏸','🏒','🏑','🥍','🏏','🪃','🥅','⛳','🪁','🏹','🎣','🤿','🥊','🥋','🎽','🛹','🛼','🛷','⛸️','🥌','🎿','⛷️','🏂','🪂','🏋️','🤼','🤸','🤺','⛹️','🏊','🚣','🧗','🚴','🚵','🎖️','🏆','🥇','🥈','🥉','🏅','🎪','🤹','🎭','🎨','🎬','🎤','🎧','🎼','🎹','🥁','🪘','🎷','🎺','🪗','🎸','🪕','🎻','🎲','♟️','🎯','🎳','🎮','🎰','🧩','🪄','🧸','🪆','🎫','🎟️']
  },
  {
    name: 'objects', label: '物品', icon: '💡',
    emojis: ['💡','🔦','🕯️','🪔','🔋','🔌','📱','📲','💻','⌨️','🖥️','🖨️','🖱️','🖲️','💽','💾','💿','📀','📼','📷','📸','📹','🎥','📽️','🎞️','📞','☎️','📟','📠','📺','📻','🎙️','🎚️','🎛️','🧭','⏱️','⏲️','⏰','🕰️','⌛','⏳','📡','🧲','🔮','🪅','🖼️','🧵','🪡','🧶','🪢','🕶️','👓','🥽','🦺','👔','👕','👖','🧣','🧤','🧥','🧦','👗','👘','🥻','🩱','🩲','🩳','👙','👚','👛','👜','👝','🛍️','🎒','🩴','👞','👟','🥾','🥿','👠','👡','🩰','👢','👑','👒','🎩','🧢','🪖','⛑️','💄','💍','💎','🔇','🔈','🔉','🔊','📢','📣','📯','🔔','🔕']
  },
  {
    name: 'symbols', label: '符号', icon: '❤️',
    emojis: ['❤️','🧡','💛','💚','💙','💜','🖤','🤍','🤎','❤️‍🔥','❤️‍🩹','💔','❣️','💕','💞','💓','💗','💖','💘','💝','💟','☮️','✝️','☪️','🕉️','☸️','✡️','🔯','🕎','☯️','☦️','🛐','⛎','♈','♉','♊','♋','♌','♍','♎','♏','♐','♑','♒','♓','🆔','⚛️','🉑','☢️','☣️','📴','📳','🈶','🈚','🈸','🈺','🈷️','✴️','🆚','💮','🉐','㊙️','㊗️','🈴','🈵','🈹','🈲','🅰️','🅱️','🆎','🆑','🅾️','🆘','❌','⭕','🛑','⛔','📛','🚫','💯','💢','♨️','🚷','🚯','🚳','🚱','🔞','📵','🚭','❗','❕','❓','❔','‼️','⁉️','🔅','🔆','〽️','⚠️','🚸','🔱','⚜️','🔰','♻️','✅','🈯','💹','❇️','✳️','❎','🌐','💠','Ⓜ️','🌀','💤','🏧','🚾','♿','🅿️','🛗','🈳','🈂️','🛂','🛃','🛄','🛅','🚹','🚺','🚼','⚧','🚻','🚮','🎦','📶','🈁','🔣','ℹ️','🔤','🔡','🔠','🆖','🆗','🆙','🆒','🆕','🆓','0️⃣','1️⃣','2️⃣','3️⃣','4️⃣','5️⃣','6️⃣','7️⃣','8️⃣','9️⃣','🔟','🔢','#️⃣','*️⃣','⏏️','▶️','⏸️','⏯️','⏹️','⏺️','⏭️','⏮️','⏩','⏪','⏫','⏬','◀️','🔼','🔽','➡️','⬅️','⬆️','⬇️','↗️','↘️','↙️','↖️','↕️','↔️','↪️','↩️','⤴️','⤵️','🔀','🔁','🔂','🔄','🔃','🎵','🎶','➕','➖','➗','✖️','🟰','♾️','💲','💱','™️','©️','®️','👁️‍🗨️','🔚','🔙','🔛','🔝','🔜']
  },
]

/** emoji 关键词映射表，用于搜索 */
const EMOJI_KEYWORDS: Record<string, string[]> = {
  '😀': ['笑','开心','高兴','smile','happy'], '😃': ['笑','开心','smile'], '😄': ['笑','开心','smile'],
  '😁': ['笑','开心','grin'], '😆': ['笑','哈哈','laugh'], '😅': ['尴尬','sweat'], '🤣': ['笑','大笑','rofl'],
  '😂': ['笑哭','joy'], '🙂': ['微笑','smile'], '😉': ['眨眼','wink'], '😊': ['害羞','smile'],
  '😇': ['天使','angel'], '🥰': ['爱','喜欢','love'], '😍': ['爱','花痴','love'], '🤩': ['激动','star'],
  '😘': ['飞吻','kiss'], '😗': ['吻','kiss'], '😚': ['吻','kiss'], '😙': ['吻','kiss'],
  '😋': ['好吃','yummy'], '😛': ['吐舌','tongue'], '😜': ['眨眼','吐舌','wink'],
  '🤪': ['疯狂','crazy'], '😝': ['吐舌','tongue'], '🤑': ['钱','money'], '🤗': ['拥抱','hug'],
  '🤭': ['捂嘴','giggle'], '🤫': ['安静','嘘','shush'], '🤔': ['想','思考','think'],
  '🤐': ['闭嘴','zip'], '🤨': ['怀疑','skeptic'], '😐': ['无语','neutral'], '😑': ['无语','面无表情'],
  '😶': ['沉默','silent'], '😏': ['坏笑','smirk'], '😒': ['不高兴','unamused'], '🙄': ['翻白眼','eyeroll'],
  '😬': ['尴尬','grimace'], '😌': ['放松','relieved'], '😔': ['沮丧','sad'], '😪': ['困','sleepy'],
  '🤤': ['流口水','drool'], '😴': ['睡觉','sleep'], '😷': ['口罩','sick'], '🤒': ['生病','fever'],
  '🤕': ['受伤','hurt'], '🤢': ['恶心','nausea'], '🤮': ['呕吐','vomit'], '🥵': ['热','hot'],
  '🥶': ['冷','cold'], '🥴': ['晕','dizzy'], '😵': ['晕','dizzy'], '🤯': ['爆炸','mind blown'],
  '🤠': ['牛仔','cowboy'], '🥳': ['派对','party'], '😎': ['酷','cool'], '🤓': ['书呆子','nerd'],
  '🧐': ['审视','monocle'], '😕': ['困惑','confused'], '😟': ['担心','worried'], '🙁': ['不开心','frown'],
  '😮': ['惊讶','surprise'], '😯': ['惊讶','hushed'], '😲': ['震惊','astonished'], '😳': ['脸红','flushed'],
  '🥺': ['求你','pleading'], '🥹': ['感动','tears'], '😢': ['哭','cry'], '😭': ['大哭','sob'],
  '😱': ['尖叫','scream'], '😖': ['困扰','confounded'], '😣': ['忍耐','persevere'], '😞': ['失望','disappointed'],
  '😓': ['冷汗','sweat'], '😩': ['疲惫','weary'], '😫': ['累','tired'], '🥱': ['打哈欠','yawn'],
  '😤': ['生气','huff'], '😡': ['愤怒','angry'], '😠': ['生气','angry'], '🤬': ['骂人','curse'],
  '😈': ['恶魔','devil'], '👿': ['恶魔','devil'], '💀': ['骷髅','skull'], '💩': ['屎','poop'],
  '🤡': ['小丑','clown'], '👹': ['鬼','ogre'], '👺': ['鬼','goblin'], '👻': ['幽灵','ghost'],
  '👽': ['外星人','alien'], '👾': ['游戏','alien'], '🤖': ['机器人','robot'],
  '👋': ['你好','挥手','hi','wave'], '👍': ['赞','好','like','good'], '👎': ['踩','不好','bad'],
  '👌': ['好','ok'], '✌️': ['胜利','peace','耶'], '🤞': ['祈祷','cross fingers','好运'],
  '👏': ['鼓掌','clap'], '🙏': ['谢谢','pray','拜托'], '💪': ['加油','strong','肌肉'],
  '🤝': ['握手','handshake'], '👊': ['拳头','fist'], '✊': ['拳头','fist'],
  '❤️': ['爱心','love','爱'], '🧡': ['爱心','love'], '💛': ['爱心','love'], '💚': ['爱心','love'],
  '💙': ['爱心','love'], '💜': ['爱心','love'], '🖤': ['爱心','love'], '💔': ['心碎','broken heart'],
  '💕': ['爱心','love'], '💯': ['满分','perfect','100'], '✅': ['完成','yes','对'], '❌': ['错','no','不'],
  '🔥': ['火','fire','热'], '⭐': ['星星','star'], '🌟': ['星星','star'], '✨': ['闪光','sparkle'],
  '🎉': ['庆祝','party'], '🎊': ['庆祝','confetti'], '🎁': ['礼物','gift'], '🎂': ['蛋糕','birthday','生日'],
  '🎄': ['圣诞','christmas'], '🎃': ['万圣节','halloween'],
  '🐶': ['狗','dog'], '🐱': ['猫','cat'], '🐭': ['老鼠','mouse'], '🐹': ['仓鼠','hamster'],
  '🐰': ['兔子','rabbit'], '🦊': ['狐狸','fox'], '🐻': ['熊','bear'], '🐼': ['熊猫','panda'],
  '🐨': ['考拉','koala'], '🐯': ['老虎','tiger'], '🦁': ['狮子','lion'], '🐮': ['牛','cow'],
  '🐷': ['猪','pig'], '🐸': ['青蛙','frog'], '🐵': ['猴子','monkey'], '🐔': ['鸡','chicken'],
  '🐧': ['企鹅','penguin'], '🐦': ['鸟','bird'], '🐝': ['蜜蜂','bee'], '🐢': ['乌龟','turtle'],
  '🍎': ['苹果','apple'], '🍌': ['香蕉','banana'], '🍉': ['西瓜','watermelon'], '🍇': ['葡萄','grape'],
  '🍓': ['草莓','strawberry'], '🍊': ['橙子','orange'], '🍕': ['披萨','pizza'], '🍔': ['汉堡','burger'],
  '🍟': ['薯条','fries'], '🍜': ['面','noodle'], '🍣': ['寿司','sushi'], '🍰': ['蛋糕','cake'],
  '☕': ['咖啡','coffee'], '🍺': ['啤酒','beer'], '🍻': ['干杯','cheers'], '🥂': ['干杯','champagne'],
  '⚽': ['足球','soccer'], '🏀': ['篮球','basketball'], '🎮': ['游戏','game'], '🎵': ['音乐','music'],
  '🎤': ['麦克风','mic'], '🎧': ['耳机','headphones'], '📚': ['书','book'], '✏️': ['铅笔','pencil'],
  '💻': ['电脑','computer'], '📱': ['手机','phone'], '📷': ['相机','camera'], '💡': ['灯泡','idea'],
  '🔑': ['钥匙','key'], '🏠': ['家','house'], '🚗': ['汽车','car'], '✈️': ['飞机','airplane'],
  '🚀': ['火箭','rocket'], '⏰': ['闹钟','clock','时间'], '💰': ['钱','money'], '💎': ['钻石','diamond'],
  '🔔': ['铃铛','bell'], '🌈': ['彩虹','rainbow'], '☀️': ['太阳','sun'], '🌙': ['月亮','moon'],
  '⚡': ['闪电','lightning'], '❄️': ['雪花','snow'], '☔': ['雨','rain'], '🌺': ['花','flower'],
  '🌹': ['玫瑰','rose'], '🍀': ['四叶草','clover'], '🌳': ['树','tree'],
}

const filteredEmojis = computed(() => {
  if (!query.value) return categories[activeTab.value].emojis
  const q = query.value.toLowerCase().trim()
  if (!q) return categories[activeTab.value].emojis
  const allEmojis = [...new Set(categories.flatMap(c => c.emojis))]
  return allEmojis.filter(emoji => {
    const keywords = EMOJI_KEYWORDS[emoji]
    if (!keywords) return false
    return keywords.some(kw => kw.includes(q) || q.includes(kw))
  })
})

function onSelect(emoji: string) {
  emit('select', emoji)
}
</script>

<style scoped>
.emoji-picker {
  position: absolute; bottom: 100%; right: 12px;
  width: 340px; max-height: 360px;
  background: var(--bg-menu); border-radius: 12px;
  box-shadow: var(--shadow-lg);
  display: flex; flex-direction: column;
  margin-bottom: 4px; z-index: 60;
  overflow: hidden;
}

.ep-search-wrap { padding: 8px 10px 4px; }
.ep-search {
  width: 100%; height: 32px; border: none; border-radius: 16px;
  background: var(--bg-input); padding: 0 12px; font-size: 13px;
  outline: none; font-family: inherit; box-sizing: border-box;
  color: var(--text-primary);
}
.ep-search:focus { background: var(--bg-input-focus); box-shadow: 0 0 0 2px var(--accent); }
.ep-search::placeholder { color: var(--text-secondary); }

.ep-tabs {
  display: flex; border-bottom: 1px solid var(--border-color);
  padding: 0 4px;
}
.ep-tab {
  flex: 1; border: none; background: transparent;
  font-size: 18px; padding: 6px 0; cursor: pointer;
  border-bottom: 2px solid transparent; transition: all 0.12s;
  line-height: 1.2;
}
.ep-tab:hover { background: var(--bg-hover); }
.ep-tab.active { border-bottom-color: var(--accent); }

.ep-grid-wrap {
  flex: 1; overflow-y: auto; padding: 6px;
  max-height: 260px;
}
.ep-grid-wrap::-webkit-scrollbar { width: 4px; }
.ep-grid-wrap::-webkit-scrollbar-thumb { background: var(--scrollbar-thumb); border-radius: 2px; }

.ep-grid {
  display: grid; grid-template-columns: repeat(8, 1fr);
  gap: 2px;
}

.ep-emoji {
  display: flex; align-items: center; justify-content: center;
  font-size: 22px; padding: 4px; border: none;
  background: transparent; border-radius: 8px;
  cursor: pointer; transition: background 0.1s;
  line-height: 1;
}
.ep-emoji:hover { background: var(--bg-hover); }

.ep-empty {
  text-align: center; color: var(--text-secondary);
  font-size: 13px; padding: 24px 0;
}
</style>
