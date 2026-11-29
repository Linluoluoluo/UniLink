import type { ActivityNotice } from '@/api/activity'

const taskKinds = ['change', 'transfer', 'leave_request', 'invitation', 'consultation', 'application']

export function isRelevantNotice(notice: ActivityNotice, student: boolean) {
  return student || !['invitation', 'application'].includes(notice.kind)
}

export function isActivityTask(notice: ActivityNotice) {
  return taskKinds.includes(notice.kind)
}

export function pendingActivityTasks(notices: ActivityNotice[], student: boolean) {
  return notices.filter(notice => notice.state === 'pending' && isActivityTask(notice) && isRelevantNotice(notice, student))
}
