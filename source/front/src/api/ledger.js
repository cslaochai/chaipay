import request from './request'

export default {
  trialBalance: () => request.get('/ledger/trial-balance'),
  accounts: (params) => request.get('/ledger/accounts', { params }),
  entries: (params) => request.get('/ledger/entries', { params })
}
