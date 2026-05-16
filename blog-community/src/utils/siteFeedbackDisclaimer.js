import { ElMessageBox } from 'element-plus'

import { CONTACT_QQ } from '@/config/site'

const LS_KEY = 'blog-community-site-feedback-dismissed'

function escHtml(s) {
  return String(s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function buildBody(qq) {
  const safeQq = escHtml(qq)
  return `
<div class="darkroom-msgbox-body">
  <p>如果你有什么建议或发现项目有什么错误，可以联系站长 QQ：</p>
  <p class="darkroom-msgbox-code" style="margin-top:8px;font-size:1.2em;">${safeQq}</p>
</div>
`
}

/**
 * 登录后展示一次站长联系提示（用户点「我知道了站长大人」后不再弹出）。
 */
export async function showSiteFeedbackDisclaimerIfNeeded() {
  try {
    if (localStorage.getItem(LS_KEY)) return
  } catch {
    return
  }
  const qq = CONTACT_QQ || '755991743'
  try {
    await ElMessageBox.alert(buildBody(qq), '站长寄语', {
      customClass: 'darkroom-msgbox',
      dangerouslyUseHTMLString: true,
      confirmButtonText: '我知道了站长大人',
      showClose: false,
    })
    try {
      localStorage.setItem(LS_KEY, '1')
    } catch {
      // ignore
    }
  } catch {
    // 用户关闭遮罩
  }
}
