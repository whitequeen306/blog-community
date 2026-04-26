import { defineStore } from 'pinia'

/**
 * Pinia 用户状态
 * - token、userId、nickname、avatar、vipStatus
 * - isLogin getter：全局判断登录状态
 */

const LS_KEY = 'blog-community-user'

function loadPersisted() {
  try {
    const raw = localStorage.getItem(LS_KEY)
    return raw ? JSON.parse(raw) : {}
  } catch {
    return {}
  }
}

function persist(state) {
  try {
    localStorage.setItem(
      LS_KEY,
      JSON.stringify({
        token: state.token,
        userId: state.userId,
        nickname: state.nickname,
        avatar: state.avatar,
        intro: state.intro,
        vipStatus: state.vipStatus,
        likeCount: state.likeCount,
        followCount: state.followCount,
        fansCount: state.fansCount,
      }),
    )
  } catch {
    // ignore
  }
}

export const useUserStore = defineStore('user', {
  state: () => {
    const s = loadPersisted()
    return {
      token: s.token || '',
      userId: s.userId || 0,
      nickname: s.nickname || '',
      avatar: s.avatar || '',
      intro: s.intro || '',
      vipStatus: !!s.vipStatus,
      likeCount: s.likeCount || 0,
      followCount: s.followCount || 0,
      fansCount: s.fansCount || 0,
    }
  },
  getters: {
    isLogin: (state) => !!state.token,
  },
  actions: {
    /** 登录成功后写入用户信息 */
    setLogin({ token, user }) {
      this.token = token
      this.userId = user?.userId || 0
      this.nickname = user?.nickname || ''
      this.avatar = user?.avatar || ''
      this.intro = user?.intro || ''
      this.vipStatus = !!user?.vipStatus
      this.likeCount = user?.likeCount || 0
      this.followCount = user?.followCount || 0
      this.fansCount = user?.fansCount || 0
      persist(this)
    },
    /** 更新用户资料（本地同步） */
    patchUser(user) {
      if (!user) return
      this.nickname = user.nickname ?? this.nickname
      this.avatar = user.avatar ?? this.avatar
      this.intro = user.intro ?? this.intro
      if (user.vipStatus != null) this.vipStatus = !!user.vipStatus
      if (user.likeCount != null) this.likeCount = Number(user.likeCount) || 0
      if (user.followCount != null) this.followCount = Number(user.followCount) || 0
      if (user.fansCount != null) this.fansCount = Number(user.fansCount) || 0
      persist(this)
    },
    /** 退出登录：清空 Pinia + localStorage */
    logout() {
      this.token = ''
      this.userId = 0
      this.nickname = ''
      this.avatar = ''
      this.intro = ''
      this.vipStatus = false
      this.likeCount = 0
      this.followCount = 0
      this.fansCount = 0
      try {
        localStorage.removeItem(LS_KEY)
      } catch {
        // ignore
      }
    },
  },
})
