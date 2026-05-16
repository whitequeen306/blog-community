import { ElMessageBox } from 'element-plus'

import { CONTACT_QQ } from '@/config/site'

const MSGBOX_OPTS = {
  customClass: 'darkroom-msgbox',
  dangerouslyUseHTMLString: true,
  showClose: false,
  distinguishCancelAndClose: true,
  confirmButtonText: '发送验证码',
  cancelButtonText: '我知道了',
}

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
  <p>由于本项目未上线真实验证码服务，如需体验完整项目获取验证码请联系站长 QQ：</p>
  <p class="darkroom-msgbox-code" style="margin-top:8px;font-size:1.2em;">${safeQq}</p>
</div>
`
}

/**
 * Demo 环境：点击「获取验证码」前先提示无真实短信服务。
 * @returns {Promise<boolean>} 用户点「发送验证码」为 true；「我知道了」或关闭为 false
 */
export async function confirmSmsCodeDisclaimer() {
  const qq = CONTACT_QQ || '755991743'
  try {
    await ElMessageBox.confirm(buildBody(qq), '验证码说明', MSGBOX_OPTS)
    return true
  } catch {
    return false
  }
}
