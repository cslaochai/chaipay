import request from './request'

/** 合规审核台：KYC 提交与审核、名单筛查 */
export default {
  kyc: (status, limit = 100) => request.get('/compliance/kyc', { params: { status, limit } }),
  submitKyc: (form) => request.post('/compliance/kyc', null, { params: form }),
  approve: (kycNo, riskLevel, remark) => request.post(`/compliance/kyc/${kycNo}/approve`, null, { params: { riskLevel, remark } }),
  reject: (kycNo, remark) => request.post(`/compliance/kyc/${kycNo}/reject`, null, { params: { remark } }),
  screen: (form) => request.post('/compliance/screen', null, { params: form }),
  screenings: (status, limit = 100) => request.get('/compliance/screenings', { params: { status, limit } })
}