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
  <p>本项目<strong>未接入真实短信</strong>。点击「发送验证码」后，请到<strong>后端运行控制台</strong>查看 6 位验证码（1 分钟内有效）。</p>
  <p>如需协助可联系站长 QQ：</p>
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
