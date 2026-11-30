import type { ActivityNotice } from '@/api/activity'

// 陌生人私聊确认已在「消息」里用未读红点提示，不再重复进入我的安排。
const taskKinds = ['change', 'transfer', 'leave_request', 'invitation', 'application']

export function isRelevantNotice(notice: ActivityNotice, student: boolean) {
  return student || !['invitation', 'application'].includes(notice.kind)
}

export function isActivityTask(notice: ActivityNotice) {
  return taskKinds.includes(notice.kind)
}

export function pendingActivityTasks(notices: ActivityNotice[], student: boolean) {
  return notices.filter(notice => notice.state === 'pending' && isActivityTask(notice) && isRelevantNotice(notice, student))
}
