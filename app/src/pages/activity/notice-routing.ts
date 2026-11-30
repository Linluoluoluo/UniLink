import type { ActivityNotice } from '@/api/activity'

// 陌生人私聊确认已在「消息」里用未读红点提示，不再重复进入我的安排。
const taskKinds = ['change', 'transfer', 'leave_request', 'invitation', 'application']

// 已下线功能的通知：旧版陌生人私聊「咨询」与群聊消息，服务端已清理，这里再兜底过滤。
function isRetiredNotice(notice: ActivityNotice) {
  return notice.kind === 'consultation' || notice.kind.startsWith('group-')
}

export function isRelevantNotice(notice: ActivityNotice, student: boolean) {
  if (isRetiredNotice(notice)) return false
  return student || !['invitation', 'application'].includes(notice.kind)
}

export function isActivityTask(notice: ActivityNotice) {
  return taskKinds.includes(notice.kind)
}

export function pendingActivityTasks(notices: ActivityNotice[], student: boolean) {
  return notices.filter(notice => notice.state === 'pending' && isActivityTask(notice) && isRelevantNotice(notice, student))
}
