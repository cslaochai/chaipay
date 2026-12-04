import request from './request'

export default {
  trialBalance: () => request.get('/ledger/trial-balance'),
  accounts: () => request.get('/ledger/accounts'),
  entries: (params) => request.get('/ledger/entries', { params })
}
