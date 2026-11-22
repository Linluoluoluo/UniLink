import { request } from '@/utils/request'

export interface VerificationRecord {
  id: number
  userId: number
  nickname: string | null
  realName: string | null
  type: string
  status: string
  content: string | null
  schoolId: number | null
  schoolName: string | null
  reviewerId: number | null
  createdAt: string
}

export interface DemoMailboxAssignment {
  slot: number
  email: string | null
  nickname: string | null
}

export function listDemoMailboxes(): Promise<DemoMailboxAssignment[]> {
  return request<DemoMailboxAssignment[]>({ url: '/admin/demo-mailboxes' })
}

export function listVerifications(status: string): Promise<VerificationRecord[]> {
  return request<VerificationRecord[]>({
    url: `/admin/verifications?status=${encodeURIComponent(status)}`,
  })
}

export function reviewVerification(
  id: number,
  approved: boolean,
  schoolId: number | null
): Promise<VerificationRecord> {
  return request<VerificationRecord>({
    url: `/admin/verifications/${id}/review`,
    method: 'POST',
    data: { approved, schoolId },
  })
}
